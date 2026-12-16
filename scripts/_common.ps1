# Shared helpers for the start/stop scripts. PIDs and logs go to scripts/logs/.
$ErrorActionPreference = 'Stop'
$Root = Split-Path $PSScriptRoot -Parent
$LogDir = Join-Path $PSScriptRoot 'logs'
New-Item -ItemType Directory -Force $LogDir | Out-Null

function Get-DevProcess($Name) {
    $pidFile = Join-Path $LogDir "$Name.pid"
    if (-not (Test-Path $pidFile)) { return $null }
    $id, $started = (Get-Content $pidFile) -split ' '
    $process = Get-Process -Id $id -ErrorAction SilentlyContinue
    # Windows reuses PIDs, so the start time must match too
    if ($process -and "$($process.StartTime.ToFileTimeUtc())" -eq $started) { return $process }
    return $null
}

function Start-DevProcess($Name, $Port, $Directory, $Command) {
    if (Get-DevProcess $Name) { Write-Host "$Name is already running."; return }
    if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) {
        Write-Host "Port $Port is in use, $Name not started."; exit 1
    }
    $log = Join-Path $LogDir "$Name.log"
    $process = Start-Process cmd.exe -ArgumentList "/c $Command > `"$log`" 2>&1" `
        -WorkingDirectory $Directory -WindowStyle Hidden -PassThru
    "$($process.Id) $($process.StartTime.ToFileTimeUtc())" | Set-Content (Join-Path $LogDir "$Name.pid")
    Write-Host "Starting $Name (log: $log)"
}

function Wait-DevPort($Name, $Port, $Seconds) {
    for ($i = 0; $i -lt $Seconds; $i++) {
        if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) {
            Write-Host "$Name is up on port $Port."; return
        }
        if (-not (Get-DevProcess $Name)) { break }
        Start-Sleep -Seconds 1
    }
    Write-Host "$Name did not come up. Last log lines:"
    Get-Content (Join-Path $LogDir "$Name.log") -Tail 30
    exit 1
}

function Stop-DevProcess($Name) {
    $process = Get-DevProcess $Name
    if ($process) {
        # /T also stops the child processes (the JVM started by Maven, the node started by pnpm)
        taskkill /PID $process.Id /T /F | Out-Null
        Write-Host "Stopped $Name."
    } else {
        Write-Host "$Name is not running."
    }
    Remove-Item (Join-Path $LogDir "$Name.pid") -ErrorAction SilentlyContinue
}
