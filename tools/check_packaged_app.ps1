$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$jarPath = Join-Path $projectRoot 'target/paper-knowledge-base-2.0.0.jar'
$probeClasses = Join-Path $projectRoot 'target/test-classes'
$checkDir = Join-Path $projectRoot ('work/packaged-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $checkDir -Force | Out-Null
$javaExe = (Get-Command java).Source
Push-Location $checkDir
try {
    & $javaExe '-cp' ($jarPath + [IO.Path]::PathSeparator + $probeClasses) 'PackagedProbe'
    if ($LASTEXITCODE -ne 0) { throw 'Packaged database persistence probe failed.' }
} finally { Pop-Location }

Add-Type @'
using System;
using System.Text;
using System.Runtime.InteropServices;
public static class PackagedWindowCheck {
    public delegate bool EnumProc(IntPtr h, IntPtr p);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc callback, IntPtr p);
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint id);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint message, IntPtr w, IntPtr l);
    public static IntPtr Find(uint id) {
        IntPtr found=IntPtr.Zero;
        EnumWindows((h,p)=>{uint current;GetWindowThreadProcessId(h,out current);if(current==id && IsWindowVisible(h)){found=h;return false;}return true;},IntPtr.Zero);
        return found;
    }
    public static string Title(IntPtr h) {var s=new StringBuilder(512);GetWindowText(h,s,512);return s.ToString();}
}
'@
$start = [Diagnostics.ProcessStartInfo]::new($javaExe)
$start.WorkingDirectory = $checkDir
$start.UseShellExecute = $false
$start.CreateNoWindow = $true
$start.ArgumentList.Add('-jar')
$start.ArgumentList.Add($jarPath)
$process = [Diagnostics.Process]::Start($start)
try {
    $deadline = [DateTime]::UtcNow.AddSeconds(20)
    $window = [IntPtr]::Zero
    while ([DateTime]::UtcNow -lt $deadline -and -not $process.HasExited) {
        $window = [PackagedWindowCheck]::Find([uint32]$process.Id)
        if ($window -ne [IntPtr]::Zero) { break }
        Start-Sleep -Milliseconds 100
    }
    if ($window -eq [IntPtr]::Zero) { throw 'The packaged GUI did not appear.' }
    $title = [PackagedWindowCheck]::Title($window)
    if ($title -notlike 'Paper Knowledge Base*') { throw ('Unexpected startup window: ' + $title) }
    $closeDeadline = [DateTime]::UtcNow.AddSeconds(20)
    while (-not $process.HasExited -and [DateTime]::UtcNow -lt $closeDeadline) {
        # A close request during initial refresh correctly displays the pending-operation
        # message. Close that message and retry the frame after the query completes.
        $visible = [PackagedWindowCheck]::Find([uint32]$process.Id)
        if ($visible -ne [IntPtr]::Zero) {
            [PackagedWindowCheck]::PostMessage($visible, 0x0010, [IntPtr]::Zero, [IntPtr]::Zero) | Out-Null
        }
        $process.WaitForExit(200) | Out-Null
    }
    if (-not $process.HasExited) { throw 'The packaged app did not close cleanly.' }
    if ($process.ExitCode -ne 0) { throw ('Packaged app exit code: ' + $process.ExitCode) }
    Write-Output ('JAR_STARTUP_AND_CLEAN_CLOSE_OK: ' + $title)
} finally {
    if (-not $process.HasExited) { $process.Kill() }
}
