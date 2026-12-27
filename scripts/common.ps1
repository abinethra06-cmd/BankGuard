# Shared by the other scripts. Works with Windows PowerShell 5.1 and PowerShell 7.
$ErrorActionPreference = 'Stop'
$ProjectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $ProjectRoot

function Stop-WithMessage([string]$Text) {
    Write-Host "ERROR: $Text" -ForegroundColor Red
    exit 1
}

function Confirm-Java {
    if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) {
        Stop-WithMessage 'Java was not found. Install JDK 21 and set JAVA_HOME. See docs\INSTALLATION.md, steps 1 to 3.'
    }
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java' }
    # java writes its version to the error stream, so the strict error mode is off for this line.
    $ErrorActionPreference = 'Continue'
    $text = (& $java -version 2>&1 | ForEach-Object { "$_" }) -join ' '
    $ErrorActionPreference = 'Stop'
    if ($text -notmatch 'version "(\d+)') { Stop-WithMessage "The Java version could not be read: $text" }
    if ([int]$Matches[1] -lt 21) { Stop-WithMessage "BankGuard needs JDK 21 or newer. Found: $($Matches[1])." }
}

function Read-Secret([string]$Prompt) {
    $secure = Read-Host $Prompt -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
}

function Invoke-Maven([string[]]$Arguments) {
    & (Join-Path $ProjectRoot 'mvnw.cmd') @Arguments
    if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'The command failed. Read the first line with ERROR above. Help: docs\TROUBLESHOOTING.md' }
}

# Runs the Java setup program. The administrator password exists only in this process and is removed afterwards.
function Invoke-Setup([string]$Arguments) {
    $env:DB_ADMIN_USER = 'root'
    $env:DB_ADMIN_PASSWORD = Read-Secret 'MySQL root password (from the MySQL installation)'
    try { Invoke-Maven @('-q', 'compile', 'exec:java@setup', "-Dexec.args=$Arguments") }
    finally { Remove-Item Env:DB_ADMIN_PASSWORD, Env:DB_ADMIN_USER, Env:CONFIRM_RESET -ErrorAction SilentlyContinue }
}
