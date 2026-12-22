# Verifies the real OS scheduling path with the packaged Windows app:
# the Task Scheduler entry launches RadioDroid.exe headlessly while the
# desktop app is NOT running, and the recording lands in the seeded data
# directory. Usage (after packagePortableZip):
#   powershell -File scripts\verify-os-schedule.ps1 -Zip <portable.zip> -Minutes 1
param(
    [Parameter(Mandatory = $true)][string]$Zip,
    [int]$Minutes = 1
)

$ErrorActionPreference = "Stop"
$work = Join-Path $env:TEMP ("os-schedule-verify-" + [guid]::NewGuid().ToString("N").Substring(0, 8))
New-Item -ItemType Directory -Force -Path $work | Out-Null
Write-Output "WORKDIR $work"

Expand-Archive -Path $Zip -DestinationPath $work
$exe = Get-ChildItem -Recurse -Path $work -Filter "RadioDroid.exe" | Select-Object -First 1
if (-not $exe) { throw "RadioDroid.exe not found in the package" }
$dataDir = Join-Path $work "data"
New-Item -ItemType Directory -Force -Path (Join-Path $dataDir "recordings") | Out-Null

# A reliable live stream for the probe recording. The KEXP MP3 mount is
# currently broken server-side (502 at the time of writing); its AAC mount
# answers.
$streamUrl = "https://kexp.streamguys1.com/kexp160.aac"

# Seed one schedule a few minutes ahead (Task Scheduler granularity is a
# minute; the headless process waits the exact seconds itself).
$fire = (Get-Date).AddMinutes(2)
$minuteOfDay = $fire.Hour * 60 + $fire.Minute
$oneTimeAt = [DateTimeOffset]::new($fire).ToUnixTimeMilliseconds()
$schedule = @"
{"schedules":[{"uid":1,"stationUuid":"os-task-probe","stationName":"OS Task Probe","streamUrl":"$streamUrl","title":"OS Task Probe","kind":0,"startMinuteOfDay":$minuteOfDay,"durationMinutes":$Minutes,"daysOfWeek":127,"oneTimeAt":$oneTimeAt,"enabled":true,"paddingBeforeSeconds":0,"paddingAfterSeconds":0,"createdAt":0,"lastResult":0,"lastStartedAt":0,"lastRecordingName":"","inProgress":false}]}
"@
# kind 0 = ONE_TIME in the desktop schedule model (ScheduleKind.java).
Set-Content -Path (Join-Path $dataDir "recording_schedules.json") -Value $schedule -Encoding UTF8
# PowerShell 5's -Encoding UTF8 writes a BOM that org.json cannot parse;
# rewrite the seed without one.
[System.IO.File]::WriteAllText((Join-Path $dataDir "recording_schedules.json"), $schedule, (New-Object System.Text.UTF8Encoding($false)))

$action = '"' + $exe.FullName + '" --headless-record 1 --data-dir "' + $dataDir + '"'
$taskName = "RadioDroidDesktop-Recording-1"
# schtasks reads /SD in the format of the system's locale; this host wants
# MM/dd/yyyy, and a registration that fails is fatal for the proof, so both
# common shapes are tried and the exit code is checked.
$registered = $false
foreach ($format in @("MM/dd/yyyy", "yyyy/MM/dd")) {
    $date = $fire.ToString($format)
    $out = schtasks /Create /F /TN $taskName /TR $action /SC ONCE /SD $date /ST $fire.ToString("HH:mm") 2>&1
    if ($LASTEXITCODE -eq 0) { $registered = $true; break }
    Write-Output "SCHTASKS_CREATE_RETRY format=$format exit=$LASTEXITCODE message=$out"
}
if (-not $registered) { throw "schtasks refused the task in both date formats" }
Write-Output "TASK_REGISTERED $taskName fires at $($fire.ToString('yyyy-MM-dd HH:mm')) action=$action"

# The desktop app must be closed for this proof; make sure no instance runs.
$running = Get-Process -Name "RadioDroid" -ErrorAction SilentlyContinue
if ($running) { throw "A RadioDroid.exe instance is running; the OS task proof requires the app closed." }

Write-Output "WAITING for the task to fire and the $Minutes minute recording to finish..."
$deadline = (Get-Date).AddMinutes(2 + $Minutes + 6)
do {
    Start-Sleep -Seconds 15
    $done = Test-Path (Join-Path $dataDir "recordings\*.mp3")
    if (-not $done) {
        $done = @(Get-ChildItem -Path (Join-Path $dataDir "recordings") -Filter "*.mp3" -ErrorAction SilentlyContinue).Count -gt 0
    }
} while (-not $done -and (Get-Date) -lt $deadline)

schtasks /Delete /F /TN $taskName | Out-Null

$files = Get-ChildItem -Path (Join-Path $dataDir "recordings") -File -ErrorAction SilentlyContinue
Write-Output "FILES " + (($files | ForEach-Object { "$($_.Name)=$($_.Length)B" }) -join ", ")
$schedulesAfter = Get-Content (Join-Path $dataDir "recording_schedules.json") -Raw | ConvertFrom-Json
$result = $schedulesAfter.schedules[0].lastResult
$recordingsJson = Get-Content (Join-Path $dataDir "recordings.json") -Raw -ErrorAction SilentlyContinue
$ok = ($files.Count -gt 0) -and ($result -eq 1)
Write-Output "OS_SCHEDULE_VERIFY_RESULT ok=$ok lastResult=$result files=$($files.Count)"
Write-Output "DATA_DIR $dataDir"
# The work directory is kept for inspection; remove it manually when done.
