# Gives the user of the app on Confluent only what the three services need: read, write and create the topics that start with "jobfinder.",
# and read with the groups that start with "jobfinder.". The guide of Confluent does this only with its own program:
# it runs in Docker, asks for the login of Confluent, and forgets it when it ends.
#   confluent-permissions.ps1 -Environment env-xxxxx -Cluster lkc-xxxxx -ServiceAccount sa-xxxxx
param(
    [Parameter(Mandatory)][ValidatePattern('^env-[a-z0-9]+$')][string]$Environment,
    [Parameter(Mandatory)][ValidatePattern('^lkc-[a-z0-9]+$')][string]$Cluster,
    [Parameter(Mandatory)][ValidatePattern('^sa-[a-z0-9]+$')][string]$ServiceAccount
)
$ErrorActionPreference = 'Stop'

$where = "--environment $Environment --cluster $Cluster"
$allow = "confluent kafka acl create --allow --service-account $ServiceAccount $where"
$commands = @(
    'confluent login --no-browser'
    "$allow --operations read,write,create --topic jobfinder. --prefix"
    "$allow --operations read --consumer-group jobfinder. --prefix"
    "confluent kafka acl list --service-account $ServiceAccount $where"
) -join ' && '
docker run --rm -it --entrypoint sh confluentinc/confluent-cli:4.85.0 -c $commands
if ($LASTEXITCODE -ne 0) { throw 'Something was refused: read the message above' }
Write-Host 'Done: the list above must have 4 lines, all ALLOW and all with jobfinder.'
