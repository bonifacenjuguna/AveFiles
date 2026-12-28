# Creates the AveFiles release key once, outside the project.
$ErrorActionPreference = "Stop"

$folder = Join-Path $env:USERPROFILE ".avefiles"
$key = Join-Path $folder "release.jks"
$settings = Join-Path $folder "keystore.properties"
if (Test-Path $key) { throw "A key already exists at $key. It was left untouched." }

$keytool = @(
    "$env:JAVA_HOME\bin\keytool.exe",
    "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $keytool) { $keytool = "keytool" }

function Read-Secret($prompt) {
    $secure = Read-Host $prompt -AsSecureString
    (New-Object System.Net.NetworkCredential("", $secure)).Password
}
$first = Read-Secret "Choose a password (6 or more letters and digits)"
if ($first -cnotmatch '^[A-Za-z0-9]{6,}$') { throw "Use at least 6 characters: A-Z, a-z and 0-9 only." }
if ((Read-Secret "Type it again") -cne $first) { throw "The passwords differ." }

New-Item -ItemType Directory -Force $folder | Out-Null
$env:AVEFILES_PASS = $first
try {
    & $keytool -genkeypair -keystore $key -storetype PKCS12 -alias avefiles -keyalg RSA -keysize 4096 `
        -validity 10000 -dname "CN=AveFiles" -storepass:env AVEFILES_PASS -keypass:env AVEFILES_PASS
    if ($LASTEXITCODE -ne 0) { throw "keytool failed." }
} finally {
    Remove-Item Env:\AVEFILES_PASS
}

$lines = "storeFile=release.jks", "storePassword=$first", "keyAlias=avefiles", "keyPassword=$first"
[System.IO.File]::WriteAllLines($settings, [string[]]$lines)

Write-Host "Done. Back up the folder $folder and remember the password."
