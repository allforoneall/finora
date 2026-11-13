# Starts Finora on this PC and makes it reachable from anywhere through Cloudflare Tunnel.
#
#   .\run-on-pc.ps1          start (or update) and print the public address
#   .\run-on-pc.ps1 -Stop    stop everything; data is kept
#
# Without TUNNEL_TOKEN in .env, a free quick tunnel is used and its address changes on every restart.
# With TUNNEL_TOKEN (and TUNNEL_URL) from a Cloudflare named tunnel, the address is fixed.
param([switch]$Stop)
# Docker and cloudflared log to stderr; Windows PowerShell 5 would treat that as a terminating error under 'Stop'.
$ErrorActionPreference = 'Continue'
Set-Location $PSScriptRoot
$env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User')

function Invoke-Compose { docker compose -f docker-compose.yml -f docker-compose.tunnel.yml --profile quick --profile named @args }

docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Starting Docker Desktop...'
    Start-Process 'C:\Program Files\Docker\Docker\Docker Desktop.exe'
    for ($i = 0; $i -lt 36; $i++) {
        Start-Sleep 5
        docker info *> $null
        if ($LASTEXITCODE -eq 0) { break }
    }
    if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop did not start. Open it once by hand and try again.' }
}

if ($Stop) {
    Invoke-Compose down
    exit
}

if (-not (Test-Path .env)) {
    & .\init-env.ps1
    if (-not (Test-Path .env)) { throw 'Creating .env failed.' }
}
$settings = @{}
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object { $k, $v = $_ -split '=', 2; $settings[$k.Trim()] = $v.Trim() }
$mode = if ($settings['TUNNEL_TOKEN']) { 'named' } else { 'quick' }

# Only the chosen tunnel runs; the other one is removed if it was running before.
$other = if ($mode -eq 'named') { 'tunnel-quick' } else { 'tunnel-named' }
Invoke-Compose rm -sf $other *> $null

docker compose -f docker-compose.yml -f docker-compose.tunnel.yml --profile $mode up -d --build --remove-orphans
if ($LASTEXITCODE -ne 0) { throw 'Starting the containers failed. If a download was cut off, run this again.' }

if ($mode -eq 'named') {
    $url = $settings['TUNNEL_URL']
    if (-not $url) { Write-Warning 'Set TUNNEL_URL=https://<your hostname>/ in .env to have it checked and printed here.' }
} else {
    $url = $null
    for ($i = 0; $i -lt 30 -and -not $url; $i++) {
        Start-Sleep 2
        $found = docker compose -f docker-compose.yml -f docker-compose.tunnel.yml --profile quick logs tunnel-quick 2>&1 |
            Select-String -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' | Select-Object -Last 1
        if ($found) { $url = $found.Matches[0].Value + '/' }
    }
    if (-not $url) { throw 'The quick tunnel did not report an address. See: docker compose logs tunnel-quick' }
    Set-Content -Path .tunnel-url -Value $url -Encoding ascii
}

if ($url) {
    Write-Host "Waiting for $url ..."
    $up = $false
    for ($i = 0; $i -lt 40 -and -not $up; $i++) {
        $health = curl.exe -s --max-time 5 "${url}actuator/health"
        $up = $health -match '"UP"'
        if (-not $up) { Start-Sleep 3 }
    }
    if (-not $up) { Write-Warning 'The backend did not answer yet. Check: docker compose logs backend' }
    Write-Host ''
    Write-Host "Finora is live at $url"
    Write-Host "Build the app for it:  ..\frontend\android\make-release.ps1 -ApiUrl $url"
}
