# Copies the backend and deploy files to the server and (re)starts Finora there.
#
#   .\upload.ps1 -Server ubuntu@152.67.1.2 -Key C:\Users\satvi\.ssh\oracle.key
#   .\upload.ps1 -Server ubuntu@152.67.1.2 -Key ... -CopyOnly    first time, before init-env.sh
#
# Local secrets (backend/config, deploy/.env) and build output are never uploaded.
param(
    [Parameter(Mandatory)][string]$Server,
    [Parameter(Mandatory)][string]$Key,
    [switch]$CopyOnly
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$archive = Join-Path $env:TEMP 'finora-deploy.tgz'

Push-Location $root
try {
    tar -czf $archive --exclude=backend/target --exclude=backend/data --exclude=backend/config `
        --exclude=backend/.idea --exclude=backend/.mvn --exclude=deploy/.env --exclude=deploy/backups `
        --exclude=deploy/site/*.apk backend deploy
    if ($LASTEXITCODE -ne 0) { throw 'Packing failed.' }
} finally {
    Pop-Location
}

$sshOpts = @('-i', $Key, '-o', 'StrictHostKeyChecking=accept-new', '-o', 'ConnectTimeout=15')
scp @sshOpts $archive "${Server}:finora-deploy.tgz"
if ($LASTEXITCODE -ne 0) { throw 'Upload failed.' }

$start = if ($CopyOnly) { 'echo Copied.' } else { 'cd ~/finora/deploy && docker compose up -d --build && docker compose ps' }
ssh @sshOpts $Server "mkdir -p ~/finora && tar -xzf ~/finora-deploy.tgz -C ~/finora && rm ~/finora-deploy.tgz && sed -i 's/\r$//' ~/finora/deploy/*.sh ~/finora/deploy/Caddyfile && chmod +x ~/finora/deploy/*.sh && $start"
if ($LASTEXITCODE -ne 0) { throw 'Remote step failed.' }
Remove-Item $archive
