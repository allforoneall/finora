# Windows version of backup.sh for Finora running on this PC. Keeps 14 days in deploy\backups.
# Schedule daily: Task Scheduler -> Create Basic Task -> Program "powershell.exe",
#   arguments: -ExecutionPolicy Bypass -File C:\Users\satvi\Documents\mark1\deploy\backup.ps1
# Native tools log to stderr; Windows PowerShell 5 would treat that as a terminating error under 'Stop'.
$ErrorActionPreference = 'Continue'
Set-Location $PSScriptRoot
function Assert-Ok([string]$Step) { if ($LASTEXITCODE -ne 0) { throw "Backup failed at: $Step" } }
$env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User')

$mongoPassword = ((Get-Content .env) -match '^MONGO_PASSWORD=') -replace '^MONGO_PASSWORD=', ''
$dir = New-Item -ItemType Directory -Force backups
$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'

# Dumps are written inside the containers and copied out, so binary data never passes through a PowerShell pipe.
docker compose exec -T postgres pg_dump -U finora -d finora --format=custom --file=/tmp/backup.dump; Assert-Ok 'pg_dump'
docker compose cp postgres:/tmp/backup.dump "$dir\postgres-$stamp.dump"; Assert-Ok 'copy PostgreSQL dump'
docker compose exec -T mongo mongodump --quiet --username finora --password $mongoPassword `
    --authenticationDatabase admin --db finora --gzip --archive=/tmp/backup.archive.gz; Assert-Ok 'mongodump'
docker compose cp mongo:/tmp/backup.archive.gz "$dir\mongo-$stamp.archive.gz"; Assert-Ok 'copy MongoDB dump'

Get-ChildItem $dir -File | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-14) } | Remove-Item
Write-Host "Backup ok: $stamp"
