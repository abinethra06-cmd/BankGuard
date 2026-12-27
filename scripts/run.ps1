# Starts the application.
. "$PSScriptRoot\common.ps1"
Confirm-Java
if (-not (Test-Path .env)) { Stop-WithMessage 'There is no .env file. Run .\scripts\setup.ps1 first.' }
Invoke-Maven @('clean', 'javafx:run')
