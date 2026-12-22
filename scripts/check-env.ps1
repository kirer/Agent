$ErrorActionPreference = 'Stop'

if (-not $env:JAVA_HOME) {
    throw 'JAVA_HOME is not set. Point it to JDK 17.'
}

$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) {
    throw "java.exe not found under JAVA_HOME: $env:JAVA_HOME"
}

$versionText = (& $java -version 2>&1 | Out-String)
if ($LASTEXITCODE -ne 0) {
    throw "java -version failed: $versionText"
}
if ($versionText -notmatch 'version "(\d+)') {
    throw "Cannot parse Java version: $versionText"
}
$major = [int]$Matches[1]
if ($major -lt 17) {
    throw "JDK 17 or newer is required. Found major version $major."
}

if (-not $env:ANDROID_HOME) {
    throw 'ANDROID_HOME is not set. Point it to the Android SDK.'
}
$sdk = $env:ANDROID_HOME
$platform = Join-Path $sdk 'platforms\android-36'
$buildTools = Join-Path $sdk 'build-tools\36.0.0'
if (-not (Test-Path -LiteralPath $platform -PathType Container)) {
    throw "Android SDK platform 36 is missing: $platform"
}
if (-not (Test-Path -LiteralPath $buildTools -PathType Container)) {
    throw "Android build-tools 36.0.0 is missing: $buildTools"
}

$adb = Get-Command adb -ErrorAction SilentlyContinue
if ($adb) {
    Write-Output "adb: $($adb.Source)"
} else {
    Write-Output 'adb: not found on PATH. Device verification is unavailable.'
}

Write-Output "JAVA_HOME=$env:JAVA_HOME (major $major)"
Write-Output "ANDROID_HOME=$sdk"
Write-Output 'Environment check passed.'
