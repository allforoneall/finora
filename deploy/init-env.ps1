# Windows version of init-env.sh: creates deploy/.env with new random passwords and keys. Run once.
param([string]$Domain = 'localhost')
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (Test-Path .env) {
    throw '.env already exists. Replacing MARK1_PII_KEY would make every stored PAN unreadable, so it is not overwritten.'
}

$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
function New-RandomBytes([int]$Count) { $bytes = New-Object byte[] $Count; $rng.GetBytes($bytes); , $bytes }
function New-Hex([int]$Count) { -join ((New-RandomBytes $Count) | ForEach-Object { $_.ToString('x2') }) }

$lines = @(
    "DOMAIN=$Domain"
    "POSTGRES_PASSWORD=$(New-Hex 24)"
    "MONGO_PASSWORD=$(New-Hex 24)"
    "MARK1_JWT_SECRET=$([Convert]::ToBase64String((New-RandomBytes 48)))"
    "MARK1_PII_KEY=$([Convert]::ToBase64String((New-RandomBytes 32)))"
    "MARK1_ADMIN_TOKEN_ID=$([guid]::NewGuid())"
    '# SMTP for password reset codes, e.g. smtp.gmail.com with an app password:'
    'SMTP_HOST='
    'SMTP_USERNAME='
    'SMTP_PASSWORD='
    'MAIL_FROM='
    '# For a fixed address, paste the token of a Cloudflare named tunnel and its public URL:'
    'TUNNEL_TOKEN='
    'TUNNEL_URL='
)
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '.env'), ($lines -join "`n") + "`n", [Text.UTF8Encoding]::new($false))

$backup = Join-Path $env:USERPROFILE '.finora'
New-Item -ItemType Directory -Force $backup | Out-Null
Copy-Item .env (Join-Path $backup 'pc-server.env')
Write-Host "Wrote deploy\.env and a copy in $backup\pc-server.env."
Write-Host 'Keep that copy safe: without MARK1_PII_KEY the stored PANs cannot be decrypted.'
