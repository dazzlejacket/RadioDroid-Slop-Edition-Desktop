# Drives the running RadioDroid Desktop window: activates it, sends tab
# shortcuts and clicks the navigation rail at computed positions, capturing
# each screen with PrintWindow. Usage:
#   .\capture-screens.ps1 -OutDir <dir> [-Scale 2]
param(
    [Parameter(Mandatory = $true)][string]$OutDir,
    [double]$Scale = 2.0
)

Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
public class WinCap2 {
    [DllImport("user32.dll")] public static extern IntPtr FindWindowW([MarshalAs(UnmanagedType.LPWStr)] string cls, [MarshalAs(UnmanagedType.LPWStr)] string title);
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr hWnd, out RECT rect);
    [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr hWnd, IntPtr hdc, uint flags);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr hWnd);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint flags, int dx, int dy, uint data, UIntPtr extra);
    [DllImport("user32.dll")] public static extern IntPtr SendMessageW(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);
    public struct RECT { public int Left, Top, Right, Bottom; }
}
"@

if (-not (Test-Path $OutDir)) { New-Item -ItemType Directory -Force -Path $OutDir | Out-Null }

$hwnd = [WinCap2]::FindWindowW($null, "RadioDroid Desktop")
if ($hwnd -eq [IntPtr]::Zero) {
    Get-Process | Where-Object { $_.MainWindowTitle -like "*RadioDroid Desktop*" } | ForEach-Object {
        if ($hwnd -eq [IntPtr]::Zero) { $hwnd = $_.MainWindowHandle }
    }
}
if ($hwnd -eq [IntPtr]::Zero) { Write-Error "RadioDroid Desktop window not found."; exit 1 }
[WinCap2]::SetForegroundWindow($hwnd) | Out-Null
Start-Sleep -Milliseconds 800
$rect = New-Object WinCap2+RECT
[WinCap2]::GetWindowRect($hwnd, [ref]$rect) | Out-Null
$width = $rect.Right - $rect.Left
$height = $rect.Bottom - $rect.Top
Write-Output "WINDOW at ($($rect.Left),$($rect.Top)) ${width}x${height}"

function Click-Dp([double]$xDp, [double]$yDp) {
    $x = [int]($rect.Left + $xDp * $Scale)
    $y = [int]($rect.Top + $yDp * $Scale)
    [WinCap2]::SetCursorPos($x, $y) | Out-Null
    Start-Sleep -Milliseconds 120
    [WinCap2]::mouse_event(0x0002, 0, 0, 0, [UIntPtr]::Zero)
    [WinCap2]::mouse_event(0x0004, 0, 0, 0, [UIntPtr]::Zero)
    Start-Sleep -Milliseconds 500
}

function Keys([string]$combo) {
    $shell = New-Object -ComObject WScript.Shell
    $shell.AppActivate("RadioDroid Desktop") | Out-Null
    Start-Sleep -Milliseconds 150
    $shell.SendKeys($combo)
    Start-Sleep -Milliseconds 1200
}

function Shot([string]$name) {
    $bitmap = New-Object System.Drawing.Bitmap($width, $height)
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $hdc = $graphics.GetHdc()
    [WinCap2]::PrintWindow($hwnd, $hdc, 2) | Out-Null
    $graphics.ReleaseHdc($hdc)
    $graphics.Dispose()
    $path = Join-Path $OutDir $name
    $bitmap.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bitmap.Dispose()
    Write-Output "shot $path"
}

# Shortcuts for the first tabs, then rail clicks for the rest.
# Rail: 216 dp wide, entries ~41 dp tall starting after the top bar.
Keys("^1"); Shot("desktop-new-stations.png")
Keys("^2"); Shot("desktop-new-favorites.png")
Keys("^3"); Shot("desktop-new-history.png")
Keys("^5"); Shot("desktop-new-alarm.png")
Keys("^4"); Shot("desktop-new-settings.png")

# Rail entries in drawer order: Favorites(0), Stations(1), History(2),
# Alarm(3), Scheduled(4), Add station(5), Import(6), Imported(7),
# Recordings(8), Folders(9), Search(10), then Settings after the divider.
$railX = 108
$firstY = 105
$step = 41
Click-Dp $railX ($firstY + 4 * $step); Shot("desktop-new-scheduled.png")
Click-Dp $railX ($firstY + 5 * $step); Shot("desktop-new-addstation.png")
Click-Dp $railX ($firstY + 6 * $step); Shot("desktop-new-import.png")
Click-Dp $railX ($firstY + 7 * $step); Shot("desktop-new-imported.png")
Click-Dp $railX ($firstY + 8 * $step); Shot("desktop-new-recordings.png")
Click-Dp $railX ($firstY + 9 * $step); Shot("desktop-new-folders.png")
Click-Dp $railX ($firstY + 10 * $step); Shot("desktop-new-search.png")

# Statistics and Log via Settings > Advanced buttons: go to settings, scroll
# to the bottom, click the two buttons.
Keys("^4")
Start-Sleep -Milliseconds 300
# Scroll the settings column to the bottom with the End key.
$shell = New-Object -ComObject WScript.Shell
$shell.AppActivate("RadioDroid Desktop") | Out-Null
$shell.SendKeys("{END}")
Start-Sleep -Milliseconds 900
Shot("desktop-new-settings-advanced.png")
Write-Output "NOTE: the Statistics and Show log buttons need a manual click at their on-screen positions."
