# One-command AWS deployment for Finora (Backend + Landing Page + Signed Android APK).
#
#   .\deploy-aws.ps1 -Ip 13.232.10.20 -Key C:\Users\satvi\Downloads\aws.pem
#   .\deploy-aws.ps1 -Ip 13.232.10.20 -Key C:\Users\satvi\Downloads\aws.pem -Domain api.yourdomain.in
#
# What it does:
# 1. Computes https://<ip-with-dashes>.sslip.io (or uses -Domain) for automatic Let's Encrypt HTTPS.
# 2. Uploads backend/ and deploy/ to the AWS Ubuntu server.
# 3. Installs Docker + a 2 GB swapfile (setup-server.sh) and generates secrets (init-env.sh) if first run.
# 4. Starts Caddy + Spring Boot + PostgreSQL + MongoDB via Docker Compose.
# 5. Backs up the server's .env (including MARK1_PII_KEY) to %USERPROFILE%\.finora\aws-server.env.
# 6. Builds the signed release APK & AAB pointed at the AWS HTTPS URL and uploads Finora.apk to the server's download page.
param(
    [Parameter(Mandatory)][string]$Ip,
    [Parameter(Mandatory)][string]$Key,
    [string]$User = 'ubuntu',
    [string]$Domain = '',
    [int]$VersionCode = 2,
    [string]$VersionName = '0.2.0',
    [switch]$SkipAppBuild
)
$ErrorActionPreference = 'Stop'

$Key = (Resolve-Path $Key).Path
$hostDomain = if ($Domain) { $Domain } else { ($Ip.Trim() -replace '\.', '-') + '.sslip.io' }
$apiUrl = "https://$hostDomain/"
$server = "$User@$($Ip.Trim())"
$sshOpts = @('-i', $Key, '-o', 'StrictHostKeyChecking=accept-new')

Write-Host "==> Target server : $server"
Write-Host "==> HTTPS address : $apiUrl"

# 1. Upload backend + deploy
& "$PSScriptRoot\upload.ps1" -Server $server -Key $Key -CopyOnly

# 2. Run setup-server.sh (Docker + 2 GB swapfile + firewall), init-env.sh (if .env doesn't exist), and start stack
$remoteCmd = @"
set -e
~/finora/deploy/setup-server.sh
cd ~/finora/deploy
if [ ! -f .env ]; then
  ./init-env.sh $hostDomain
fi
sudo docker compose up -d --build
sudo docker compose ps
"@ -replace "`r`n", "`n"

Write-Host "==> Provisioning Docker & starting containers on AWS (first run takes 5-8 minutes)..."
& ssh @sshOpts $server $remoteCmd
if ($LASTEXITCODE -ne 0) { throw 'Remote provisioning failed.' }

# 3. Back up .env to %USERPROFILE%\.finora\aws-server.env
$backupDir = Join-Path $env:USERPROFILE '.finora'
New-Item -ItemType Directory -Force $backupDir | Out-Null
$envBackup = Join-Path $backupDir 'aws-server.env'
& scp @sshOpts "${server}:finora/deploy/.env" $envBackup
if ($LASTEXITCODE -eq 0) {
    Write-Host "==> Backed up server .env (with MARK1_PII_KEY) to $envBackup"
}

# 4. Build signed Android APK pointed at the AWS URL and publish it to the server's download page
if (-not $SkipAppBuild) {
    $androidDir = Join-Path (Split-Path $PSScriptRoot -Parent) 'frontend\android'
    Write-Host "==> Building signed Android APK & AAB for $apiUrl ..."
    & "$androidDir\make-release.ps1" -ApiUrl $apiUrl -VersionCode $VersionCode -VersionName $VersionName
    $apkPath = Join-Path $androidDir "release\Finora-$VersionName.apk"
    if (Test-Path $apkPath) {
        Write-Host "==> Uploading Finora-$VersionName.apk to $apiUrl`Finora.apk ..."
        & scp @sshOpts $apkPath "${server}:finora/deploy/site/Finora.apk"
    }
}

Write-Host ""
Write-Host "=================================================================="
Write-Host " Finora is live on AWS!"
Write-Host " Web & APK Download : $apiUrl"
Write-Host " Direct APK Link    : ${apiUrl}Finora.apk"
Write-Host " Health Check       : ${apiUrl}actuator/health"
Write-Host "=================================================================="
