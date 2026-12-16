# Stops the local containers. Data volumes are kept.
Set-Location (Join-Path $PSScriptRoot '../..')
$compose = 'docker', 'compose', '-f', 'infra/compose.local.yaml', '--env-file', 'infra/.env'
$keepAlive = Get-CimInstance Win32_Process -Filter "Name = 'wsl.exe'" | Where-Object { $_.CommandLine -like '*sleep 2147483646*' }
wsl -- @compose stop
$code = $LASTEXITCODE
$keepAlive | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
exit $code
