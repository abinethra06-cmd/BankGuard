# Builds a Windows application with its own Java runtime.
#   .\scripts\package.ps1              folder dist\BankGuard with BankGuard.exe
#   .\scripts\package.ps1 -Installer   .msi installer (needs the WiX Toolset, see docs\INSTALLATION.md)
# MySQL is NOT included. It must be installed and set up on each computer.
param([switch]$Installer)
. "$PSScriptRoot\common.ps1"
Confirm-Java
$jpackage = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\jpackage.exe' } else { 'jpackage' }
Invoke-Maven @('-Ppackage', '-DskipTests', 'clean', 'package')
Copy-Item 'target\bankguard-1.0.0.jar' 'target\app'
if (Test-Path dist) { Remove-Item dist -Recurse -Force }

$arguments = @('--name', 'BankGuard', '--app-version', '1.0.0', '--vendor', 'BankGuard', '--input', 'target\app', '--dest', 'dist',
    '--main-jar', 'bankguard-1.0.0.jar', '--main-class', 'com.bankguard.Main', '--icon', 'scripts\bankguard.ico')
if ($Installer) { $arguments += @('--type', 'msi', '--win-shortcut', '--win-menu', '--win-dir-chooser') } else { $arguments += @('--type', 'app-image') }
& $jpackage @arguments
if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'jpackage failed. For -Installer you need the WiX Toolset.' }
Write-Host 'Finished. Look in the folder dist.' -ForegroundColor Green
Write-Host "The packaged application reads its settings from $env:USERPROFILE\.bankguard\.env"
