# Starts the site on http://localhost:8081 to try the login, with made-up ads and a database of its own (port 5433).
#   try-login.ps1             a fake Google and a fake GitHub ask who I am: no keys needed
#   try-login.ps1 -RealKeys   the real ones, with the keys made for localhost (infra/README.md). They are not saved
# Ctrl+C stops it. The data stays for the next time.
param([switch]$RealKeys)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)

function Read-Key([string]$Name) {
    $typed = Read-Host $Name -AsSecureString
    (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
}

if ($RealKeys) {
    Write-Host 'Paste the keys made for localhost. They do not appear while typing. Empty: that button is not there'
    $env:GOOGLE_CLIENT_ID = Read-Key 'Google client ID'
    $env:GOOGLE_CLIENT_SECRET = Read-Key 'Google client secret'
    $env:GITHUB_CLIENT_ID = Read-Key 'GitHub client ID'
    $env:GITHUB_CLIENT_SECRET = Read-Key 'GitHub client secret'
}

$database = 'jobfinder-login-postgres'
if (docker ps -a --filter "name=^$database$" --format '{{.Names}}') {
    docker start $database | Out-Null
} else {
    docker run -d --name $database -e POSTGRES_DB=jobfinder -e POSTGRES_USER=jobfinder -e POSTGRES_PASSWORD=jobfinder `
        -p 127.0.0.1:5433:5432 -v jobfinder-login-data:/var/lib/postgresql postgres:18.7 | Out-Null
}
if ($LASTEXITCODE -ne 0) { throw 'Docker did not start the database: is Docker Desktop open?' }

try {
    $env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5433/jobfinder'
    $env:SPRING_DATASOURCE_USERNAME = 'jobfinder'
    $env:SPRING_DATASOURCE_PASSWORD = 'jobfinder'
    $env:SPRING_DOCKER_COMPOSE_ENABLED = 'false'
    $env:SERVER_PORT = '8081'
    .\mvnw.cmd -q -pl site -am spring-boot:test-run
    exit $LASTEXITCODE
} finally {
    'GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET', 'GITHUB_CLIENT_ID', 'GITHUB_CLIENT_SECRET', 'SPRING_DATASOURCE_URL', 'SPRING_DATASOURCE_USERNAME',
        'SPRING_DATASOURCE_PASSWORD', 'SPRING_DOCKER_COMPOSE_ENABLED', 'SERVER_PORT' | ForEach-Object { Remove-Item "Env:$_" -ErrorAction SilentlyContinue }
}
