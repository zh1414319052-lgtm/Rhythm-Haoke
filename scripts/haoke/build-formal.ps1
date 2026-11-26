param([switch]$SkipChecks, [string]$VersionName='5.5.499.1302-Haoke.1', [int]$VersionCode=554991305)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Join-Path $PSScriptRoot '..\..')
if (-not $env:HAOKE_SIGNING_STORE -or -not $env:HAOKE_SIGNING_ALIAS -or -not $env:HAOKE_SIGNING_STORE_PASSWORD -or -not $env:HAOKE_SIGNING_KEY_PASSWORD) {
    throw 'Resolve the established external signing identity into process-scoped HAOKE_SIGNING_* variables first. Never use a debug key or commit credentials.'
}
$tasks=@(':app:assembleGithubRelease')
if (-not $SkipChecks) { $tasks=@(':app:testGithubReleaseUnitTest',':app:lintGithubRelease')+$tasks }
& .\gradlew.bat @tasks '-PhaokeEdition=true' "-PversionNameOverride=$VersionName" "-PversionCodeOverride=$VersionCode" '-PreleaseDateOverride=2026-11-26' --console=plain --no-daemon --no-configuration-cache
if ($LASTEXITCODE -ne 0) { throw "Formal build failed: $LASTEXITCODE" }
