# Builds the signed release app: an APK to share directly and an AAB to upload to Google Play.
#
#   .\make-release.ps1 -ApiUrl https://api.finora.in/ -VersionCode 2 -VersionName 0.2.0
#
# The first run creates the upload key in %USERPROFILE%\.finora. Back up that folder: without the key
# (and its passwords in keystore.properties) you cannot publish updates until Google resets the upload key.
param(
    [Parameter(Mandatory)][string]$ApiUrl,
    [int]$VersionCode = 1,
    [string]$VersionName = '0.1.0'
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not $ApiUrl.StartsWith('https://')) { throw 'ApiUrl must start with https://' }
if (-not $ApiUrl.EndsWith('/')) { $ApiUrl += '/' }

$keyDir = Join-Path $env:USERPROFILE '.finora'
$keyStore = Join-Path $keyDir 'finora-upload.jks'
$props = Join-Path $PSScriptRoot 'keystore.properties'

if (-not (Test-Path $props)) {
    if (Test-Path $keyStore) { throw "$keyStore exists but keystore.properties is missing. Restore it from your backup." }
    $keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $bytes = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $password = -join ($bytes | ForEach-Object { $_.ToString('x2') })
    & $keytool -genkeypair -v -keystore $keyStore -storetype PKCS12 -alias finora -keyalg RSA -keysize 4096 `
        -validity 10000 -storepass $password -keypass $password -dname 'CN=Finora, O=Finora, C=IN'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed.' }
    $storePath = $keyStore.Replace('\', '/')
    Set-Content -Path $props -Encoding ascii -Value @(
        "storeFile=$storePath", "storePassword=$password", "keyAlias=finora", "keyPassword=$password")
    Copy-Item $props (Join-Path $keyDir 'keystore.properties')
    Write-Warning "Created the upload key in $keyDir. Back up that folder now (it holds the key and its password)."
}

.\gradlew.bat :app:assembleRelease :app:bundleRelease --console=plain -q `
    "-Pfinora.releaseApiBaseUrl=$ApiUrl" "-Pfinora.versionCode=$VersionCode" "-Pfinora.versionName=$VersionName"
if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }

$out = New-Item -ItemType Directory -Force (Join-Path $PSScriptRoot 'release')
Copy-Item app\build\outputs\apk\release\app-release.apk (Join-Path $out "Finora-$VersionName.apk")
Copy-Item app\build\outputs\bundle\release\app-release.aab (Join-Path $out "Finora-$VersionName.aab")
Write-Host "Done: $out\Finora-$VersionName.apk (share directly) and .aab (Google Play), server $ApiUrl"
