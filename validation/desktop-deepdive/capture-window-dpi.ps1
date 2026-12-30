# Captures a window by (partial) title into a PNG, using PrintWindow so
# overlapping windows do not corrupt the shot. Usage:
#   .\capture-window.ps1 -Title 'RadioDroid Desktop' -Out shot.png [-DelayMs 500]
param(
    [Parameter(Mandatory = $true)][string]$Title,
    [Parameter(Mandatory = $true)][string]$Out,
    [int]$DelayMs = 400
)

Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
public class WinCap {
    [DllImport("user32.dll")] public static extern IntPtr FindWindowW([MarshalAs(UnmanagedType.LPWStr)] string cls, [MarshalAs(UnmanagedType.LPWStr)] string title);
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr hWnd, out RECT rect);
    [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr hWnd, IntPtr hdc, uint flags);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr hWnd);
    public struct RECT { public int Left, Top, Right, Bottom; }
}
"@

Start-Sleep -Milliseconds $DelayMs
$hwnd = [WinCap]::FindWindowW($null, $Title)
if ($hwnd -eq [IntPtr]::Zero) {
    # Try a partial match over top-level windows.
    Get-Process | Where-Object { $_.MainWindowTitle -like "*$Title*" } | ForEach-Object {
        if ($hwnd -eq [IntPtr]::Zero) { $hwnd = $_.MainWindowHandle }
    }
}
if ($hwnd -eq [IntPtr]::Zero) {
    Write-Error "No window with title like '$Title' found."
    exit 1
}
[WinCap]::SetForegroundWindow($hwnd) | Out-Null
Start-Sleep -Milliseconds 300
$rect = New-Object WinCap+RECT
[WinCap]::GetWindowRect($hwnd, [ref]$rect) | Out-Null
$width = ($rect.Right - $rect.Left) * 2
$height = ($rect.Bottom - $rect.Top) * 2
if ($width -le 0 -or $height -le 0) {
    Write-Error "Window rect unusable ($width x $height)."
    exit 1
}
$bitmap = New-Object System.Drawing.Bitmap($width, $height)
$graphics = [System.Drawing.Graphics]::FromImage($bitmap)
$hdc = $graphics.GetHdc()
[WinCap]::PrintWindow($hwnd, $hdc, 2) | Out-Null
$graphics.ReleaseHdc($hdc)
$graphics.Dispose()
$outDir = Split-Path -Parent $Out
if ($outDir -and -not (Test-Path $outDir)) { New-Item -ItemType Directory -Force -Path $outDir | Out-Null }
$bitmap.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$bitmap.Dispose()
Write-Output "captured $Out ($width x $height)"
