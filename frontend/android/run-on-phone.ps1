# Builds the debug app and installs it on a real phone that uses this PC's backend.
#
#   .\run-on-phone.ps1          Phone connected by USB or Wireless debugging. adb forwards the phone's
#                               localhost:8080 to this PC, so no firewall or Wi-Fi setup is needed.
#   .\run-on-phone.ps1 -Wifi    Phone on the same Wi-Fi, without adb. Needs Windows Firewall to allow
#                               inbound TCP 8080 (see frontend/ANDROID_PLAN.md, section 8).
param(
    [switch]$Wifi,
    [int]$Port = 8080
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$phones = @(adb devices | Select-String '^(\S+)\s+device$' | ForEach-Object { $_.Matches[0].Groups[1].Value } |
        Where-Object { $_ -notlike 'emulator-*' })
if ($phones.Count -eq 0) {
    throw 'No phone found. Turn on USB debugging (or Wireless debugging), connect the phone, accept the prompt, then run again.'
}
if ($phones.Count -gt 1) {
    throw "More than one phone is connected: $($phones -join ', '). Disconnect the extra ones."
}
$phone = $phones[0]

if ($Wifi) {
    $ip = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias 'Wi-Fi*' |
            Where-Object { $_.IPAddress -notlike '169.254.*' } | Select-Object -First 1).IPAddress
    if (-not $ip) { throw 'This PC has no Wi-Fi IPv4 address.' }
    $baseUrl = "http://${ip}:$Port/"
} else {
    adb -s $phone reverse "tcp:$Port" "tcp:$Port" | Out-Null
    $baseUrl = "http://127.0.0.1:$Port/"
}

if (-not (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)) {
    Write-Warning "Nothing is listening on port $Port. Start the backend before opening the app."
}

Write-Host "Building for $phone with server $baseUrl"
.\gradlew.bat :app:assembleDebug "-Pfinora.apiBaseUrl=$baseUrl" --console=plain -q
if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
adb -s $phone install -r app\build\outputs\apk\debug\app-debug.apk
if ($LASTEXITCODE -ne 0) { throw 'Install failed.' }
adb -s $phone shell am start -n com.finora.app/.MainActivity | Out-Null
Write-Host 'Finora is open on the phone.'
if (-not $Wifi) {
    Write-Host "adb reverse lasts until the phone disconnects. After reconnecting, run: adb reverse tcp:$Port tcp:$Port"
}
