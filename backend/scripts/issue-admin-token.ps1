# Prints a new admin JWT signed with the configured secret. It stays valid until it expires
# or mark1.admin.token-id is changed. Does not start the web server.
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    & .\mvnw.cmd -q spring-boot:run "-Dspring-boot.run.arguments=--mark1.admin.issue-token=true --spring.main.web-application-type=none --spring.main.banner-mode=off --logging.level.root=WARN"
} finally {
    Pop-Location
}
