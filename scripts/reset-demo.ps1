# Deletes ALL data of the demo database and loads fresh demo data.
# It works only if the database was filled by seed.sql (marker table demo_database).
. "$PSScriptRoot\common.ps1"
Confirm-Java
if (-not (Test-Path .env)) { Stop-WithMessage 'There is no .env file. Run .\scripts\setup.ps1 first.' }
Write-Host 'All customers, accounts and transactions in the demo database will be deleted.' -ForegroundColor Yellow
$answer = Read-Host 'Type DELETE DEMO DATA to continue'
if ($answer -cne 'DELETE DEMO DATA') { Stop-WithMessage 'Nothing was deleted.' }
$env:CONFIRM_RESET = $answer
Invoke-Setup '--reset-demo'
