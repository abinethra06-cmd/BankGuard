# Creates the .env file, the database, the restricted user, the tables and the demo data.
# You can run it again at any time. Existing data stays.
#   .\scripts\setup.ps1              with demo data
#   .\scripts\setup.ps1 -NoDemo      empty bank without demo logins
param([switch]$NoDemo)
. "$PSScriptRoot\common.ps1"
Confirm-Java

if (Test-Path .env) {
    Write-Host 'The existing .env file is used.'
} else {
    # The application gets its own random password. You never have to type it.
    $letters = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789'
    $bytes = New-Object byte[] 24
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $random.GetBytes($bytes)
    $random.Dispose()
    $password = 'Bg1-' + (-join ($bytes | ForEach-Object { $letters[$_ % $letters.Length] }))
    $demo = if ($NoDemo) { 'false' } else { 'true' }
    $lines = @('DB_HOST=localhost', 'DB_PORT=3306', 'DB_NAME=bankguard_db', 'DB_USER=bankguard_user', "DB_PASSWORD=$password", "BANKGUARD_DEMO=$demo", '')
    [System.IO.File]::WriteAllText((Join-Path $ProjectRoot '.env'), ($lines -join "`r`n"))
    Write-Host 'Created .env with a new random database password. Never commit this file.'
}

$arguments = if ($NoDemo) { '--schema-only' } else { '--demo' }
Invoke-Setup $arguments
Write-Host ''
Write-Host 'Setup finished. Start the application with: .\scripts\run.ps1' -ForegroundColor Green
