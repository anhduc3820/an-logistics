# Starts the backend (profile local) in the background. PostGIS, Redis and S3 must already be running.
. "$PSScriptRoot/_common.ps1"
if (-not (Test-Path "$Root/infra/.env")) { Write-Host 'Missing infra/.env: copy infra/.env.example and change the passwords.'; exit 1 }
$command = '.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" ' +
    '"-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC" ' +
    '"-Dspring-boot.run.arguments=--spring.config.import=file:../infra/.env[.properties]"'
Start-DevProcess backend 8080 "$Root/backend" $command
Wait-DevPort backend 8080 300
