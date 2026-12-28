# Has Claude read a few real ads and writes which programming languages it found: about 0.40 dollars for 20 ads, never more than 0.50.
# The ads are in target/try-programming-languages, one file each, and the answers go in result.md there. No database is touched.
# The key is asked without showing it, and it is forgotten at the end.
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
if (-not $env:ANTHROPIC_API_KEY) {
    $typed = Read-Host 'Claude API key' -AsSecureString
    $env:ANTHROPIC_API_KEY = (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
    $mine = $true
}
try {
    .\mvnw.cmd -q -pl reading -am spring-boot:test-run '-Dspring-boot.run.main-class=io.github.luigiiorio.jobfinder.analysis.TryProgrammingLanguages' "-Dspring-boot.run.arguments=$PWD\target\try-programming-languages"
} finally {
    if ($mine) { Remove-Item Env:ANTHROPIC_API_KEY }
}
exit $LASTEXITCODE
