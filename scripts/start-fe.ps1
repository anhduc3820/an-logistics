# Starts the admin web (5173) and the driver app (5174, /driver/) in the background. Run `pnpm i` in frontend/ once first.
. "$PSScriptRoot/_common.ps1"
Start-DevProcess admin 5173 "$Root/frontend" 'pnpm dev:admin'
Start-DevProcess driver 5174 "$Root/frontend" 'pnpm dev:driver'
Wait-DevPort admin 5173 60
Wait-DevPort driver 5174 60
Write-Host 'Admin:  http://localhost:5173/'
Write-Host 'Driver: http://localhost:5174/driver/'
