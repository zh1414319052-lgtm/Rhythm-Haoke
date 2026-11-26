param([switch]$WithLint)
$ErrorActionPreference = 'Stop'
$rhythmRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$savedAndroidHome = $env:ANDROID_HOME
try {
    if (-not $env:ANDROID_HOME) {
        $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android/Sdk'
    }
    $gradleArguments = @(
        ':app:testGithubDebugUnitTest', ':app:assembleGithubDebug', ':app:assembleGithubDebugAndroidTest',
        '-PversionNameOverride=5.5.499.1302-HK-QA2', '-PversionCodeOverride=554991304',
        '-PreleaseDateOverride=2026-11-24', '--console=plain', '--no-daemon'
    )
    if ($WithLint) { $gradleArguments += ':app:lintGithubDebug' }
    Push-Location -LiteralPath $rhythmRoot
    try {
        & (Join-Path $rhythmRoot 'gradlew.bat') @gradleArguments
        if ($LASTEXITCODE -ne 0) { throw "Gradle exited with $LASTEXITCODE" }
    } finally { Pop-Location }
} finally { $env:ANDROID_HOME = $savedAndroidHome }
