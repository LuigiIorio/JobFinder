# Finds the companies to add to JobFinder: everyone on our job boards with at least one ad in our countries.
# GitHub does it on its own every week, and opens a pull request (.github/workflows/new-companies.yml). This is to do it on the PC.
# It takes about an hour, because the job boards accept only a few requests at a time. It changes nothing: it only writes files.
#   1. find-companies.ps1                      if it stops, run it again: it goes on from there
#   2. target/find-companies/to-check.tsv      the doubtful ones. Write in infra/companies.csv what to do with them, and run it again
#   3. target/find-companies/migration         the migration: copy it in collection/src/main/resources/db/migration
#   4. target/find-companies/README.md         the README with the new number of companies: copy it in the main folder
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
.\mvnw.cmd -q -pl collection -am spring-boot:test-run '-Dspring-boot.run.main-class=io.github.luigiiorio.jobfinder.sync.FindCompanies'
exit $LASTEXITCODE
