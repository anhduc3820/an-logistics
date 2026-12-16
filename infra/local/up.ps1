# Starts PostGIS, Redis and RustFS with the Docker engine inside WSL, then creates the buckets.
Set-Location (Join-Path $PSScriptRoot '../..')
if (-not (Test-Path infra/.env)) { Write-Host 'Missing infra/.env: copy infra/.env.example and change the passwords.'; exit 1 }
$compose = 'docker', 'compose', '-f', 'infra/compose.local.yaml', '--env-file', 'infra/.env'
$keepAlive = Get-CimInstance Win32_Process -Filter "Name = 'wsl.exe'" | Where-Object { $_.CommandLine -like '*sleep 2147483646*' }
# WSL stops an idle distro (and its containers) once no wsl.exe session is attached.
if (-not $keepAlive) { Start-Process wsl.exe -ArgumentList '--', 'sleep', '2147483646' -WindowStyle Hidden }
wsl -- @compose up -d --wait db redis s3
if ($LASTEXITCODE) { exit $LASTEXITCODE }
wsl -- @compose run --rm -T s3-init
exit $LASTEXITCODE
