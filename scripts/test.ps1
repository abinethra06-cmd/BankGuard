# Runs the tests.
#   .\scripts\test.ps1                 unit tests, no database needed
#   .\scripts\test.ps1 -Integration    unit tests and MySQL tests in the separate database bankguard_test
param([switch]$Integration)
. "$PSScriptRoot\common.ps1"
Confirm-Java
if ($Integration) {
    if (-not (Test-Path .env)) { Stop-WithMessage 'There is no .env file. Run .\scripts\setup.ps1 first.' }
    Invoke-Setup '--test'
    Invoke-Maven @('-Pintegration', 'clean', 'verify')
} else {
    Invoke-Maven @('clean', 'test')
}
