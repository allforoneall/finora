# Moves a running Finora server to a new machine, keeping every account, bill and stored Form 16.
#
#   .\migrate-server.ps1 -OldIp 16.176.141.225 -NewIp 13.232.10.20 -Key C:\Users\satvi\Downloads\finora.pem
#   .\migrate-server.ps1 ... -NewKey C:\Users\satvi\Downloads\finora-mumbai.pem   when the new machine has its own key
#
# What it does:
# 1. Copies backend/ and deploy/ to the new machine and installs Docker there.
# 2. Stops the old backend so nothing changes mid-copy, then dumps PostgreSQL and MongoDB.
# 3. Moves the old .env (same MARK1_PII_KEY and JWT secret, so PANs stay readable and sign-ins stay valid)
#    and the dumps to the new machine, with DOMAIN switched to the new address.
# 4. Restores both databases and starts the full stack there.
# 5. Turns the old machine into a forwarder to the new one, so app builds pointing at the old address keep working.
#
# The .env copy and dumps are kept in %USERPROFILE%\.finora\migrate-<stamp>; never commit them.
param(
    [Parameter(Mandatory)][string]$OldIp,
    [Parameter(Mandatory)][string]$NewIp,
    [Parameter(Mandatory)][string]$Key,
    [string]$NewKey = '',
    [string]$User = 'ubuntu'
)
$ErrorActionPreference = 'Stop'

$Key = (Resolve-Path $Key).Path
$NewKey = if ($NewKey) { (Resolve-Path $NewKey).Path } else { $Key }
$oldDomain = ($OldIp.Trim() -replace '\.', '-') + '.sslip.io'
$newDomain = ($NewIp.Trim() -replace '\.', '-') + '.sslip.io'
$old = "$User@$($OldIp.Trim())"
$new = "$User@$($NewIp.Trim())"
$oldOpts = @('-i', $Key, '-o', 'StrictHostKeyChecking=accept-new', '-o', 'ConnectTimeout=15')
$newOpts = @('-i', $NewKey, '-o', 'StrictHostKeyChecking=accept-new', '-o', 'ConnectTimeout=15')
$work = Join-Path $env:USERPROFILE ".finora\migrate-$(Get-Date -Format yyyyMMdd-HHmm)"
New-Item -ItemType Directory -Force $work | Out-Null

function Remote([string[]]$opts, [string]$target, [string]$script) {
    ($script -replace "`r`n", "`n") | & ssh @opts $target bash
    if ($LASTEXITCODE -ne 0) { throw "Remote step failed on $target." }
}

Write-Host "==> Copying Finora to $new and installing Docker..."
& "$PSScriptRoot\upload.ps1" -Server $new -Key $NewKey -CopyOnly
Remote $newOpts $new 'set -e; ~/finora/deploy/setup-server.sh'

Write-Host "==> Stopping the old backend and dumping its databases..."
Remote $oldOpts $old @'
set -e
cd ~/finora/deploy
set -a; . ./.env; set +a
sudo docker compose stop backend
mkdir -p ~/migrate && chmod 700 ~/migrate
sudo docker compose exec -T postgres pg_dump -U finora -d finora --format=custom > ~/migrate/postgres.dump
sudo docker compose exec -T mongo mongodump --quiet --username finora --password "$MONGO_PASSWORD" \
  --authenticationDatabase admin --db finora --archive --gzip > ~/migrate/mongo.archive.gz
ls -l ~/migrate
'@

Write-Host "==> Moving secrets and data through $work ..."
& scp @oldOpts "${old}:finora/deploy/.env" "$work\.env"
& scp @oldOpts "${old}:migrate/postgres.dump" "$work\postgres.dump"
& scp @oldOpts "${old}:migrate/mongo.archive.gz" "$work\mongo.archive.gz"
if ($LASTEXITCODE -ne 0) { throw 'Download from the old server failed.' }
$envText = (Get-Content -Raw "$work\.env") -replace "`r`n", "`n" -replace '(?m)^DOMAIN=.*$', "DOMAIN=$newDomain"
[IO.File]::WriteAllText("$work\.env.new", $envText)
& scp @newOpts "$work\.env.new" "${new}:finora/deploy/.env"
& scp @newOpts "$work\postgres.dump" "$work\mongo.archive.gz" "${new}:"
if ($LASTEXITCODE -ne 0) { throw 'Upload to the new server failed.' }
Remove-Item "$work\.env.new"

Write-Host "==> Restoring databases and starting Finora on the new server..."
Remote $newOpts $new @'
set -e
cd ~/finora/deploy
chmod 600 .env
set -a; . ./.env; set +a
sudo docker compose up -d postgres mongo
for i in $(seq 1 30); do
  [ "$(sudo docker inspect -f '{{.State.Health.Status}}' finora-postgres-1)" = healthy ] &&
  [ "$(sudo docker inspect -f '{{.State.Health.Status}}' finora-mongo-1)" = healthy ] && break
  sleep 3
done
sudo docker compose exec -T postgres pg_restore -U finora -d finora --clean --if-exists --no-owner < ~/postgres.dump
sudo docker compose exec -T mongo mongorestore --quiet --username finora --password "$MONGO_PASSWORD" \
  --authenticationDatabase admin --archive --gzip --drop < ~/mongo.archive.gz
rm ~/postgres.dump ~/mongo.archive.gz
sudo docker compose up -d --build
sudo docker compose ps
'@

Write-Host "==> Waiting for https://$newDomain/ ..."
$healthy = $false
foreach ($i in 1..40) {
    try {
        if ((Invoke-RestMethod "https://$newDomain/actuator/health" -TimeoutSec 10).status -eq 'UP') { $healthy = $true; break }
    } catch { }
    Start-Sleep 6
}
if (-not $healthy) { throw "The new server did not report healthy. The old one is stopped; restart it with: ssh $old 'cd ~/finora/deploy && sudo docker compose start backend'" }
Copy-Item "$work\.env" (Join-Path $env:USERPROFILE '.finora\aws-server.env') -Force

Write-Host "==> Forwarding the old address to the new server..."
Remote $oldOpts $old @"
set -e
cd ~/finora/deploy
cp Caddyfile Caddyfile.before-migrate
cat > Caddyfile <<'EOF'
{`$DOMAIN} {
	request_body {
		max_size 16MB
	}
	reverse_proxy https://$newDomain {
		header_up Host $newDomain
	}
}
EOF
sudo docker compose restart caddy
sudo docker compose stop postgres mongo
"@

Write-Host ""
Write-Host "=================================================================="
Write-Host " Finora moved to https://$newDomain/"
Write-Host " The old address https://$oldDomain/ now forwards there."
Write-Host " Old databases are stopped but kept on the old machine as a fallback."
Write-Host " Next: .\deploy-aws.ps1 -Ip $NewIp -Key $NewKey -VersionCode <n> -VersionName <x.y.z>"
Write-Host "=================================================================="
