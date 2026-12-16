# Loads the demo data (ops/seed). Start the backend once first so Flyway has created the tables.
Set-Location (Join-Path $PSScriptRoot '../..')
if (-not (Test-Path infra/.env)) { Write-Host 'Missing infra/.env: copy infra/.env.example and change the passwords.'; exit 1 }
$compose = 'docker', 'compose', '-f', 'infra/compose.local.yaml', '--env-file', 'infra/.env'
$line = Get-Content infra/.env | Where-Object { $_ -match '^TMS_APP_PASSWORD=' } | Select-Object -First 1
$password = ($line -split '=', 2)[1]
wsl -- @compose cp ops/seed/. db:/tmp/seed
if ($LASTEXITCODE) { exit $LASTEXITCODE }
wsl -- @compose exec -T -e TMS_ENV=local -e PGHOST=127.0.0.1 -e PGDATABASE=tms -e PGUSER=tms_app -e "PGPASSWORD=$password" db bash /tmp/seed/run.sh
exit $LASTEXITCODE
