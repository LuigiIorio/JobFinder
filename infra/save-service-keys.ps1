# Saves in the protected store of AWS (Parameter Store) what the three services need. I run it myself.
#   save-service-keys.ps1                    the first time. What already exists is not touched
#   save-service-keys.ps1 -NewConfluentKey   replaces only the Confluent key, for example before it expires
# The passwords of the two new databases are made up here and never shown. The Confluent key is typed by hand and does not appear while typing.
# It is tried before it is saved, with Kafka's own tools: Docker must be on.
param([string]$AwsProfile = 'jobfinder', [string]$Region = 'eu-north-1', [switch]$NewConfluentKey)
$ErrorActionPreference = 'Stop'

function New-RandomPassword {
    $bytes = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $_.ToString('x2') })
}

function Read-Hidden([string]$Question) {
    (New-Object Net.NetworkCredential('', (Read-Host $Question -AsSecureString))).Password.Trim()
}

$existing = aws ssm describe-parameters --profile $AwsProfile --region $Region --query 'Parameters[].Name' --output text
if ($LASTEXITCODE -ne 0) { throw 'AWS did not answer: nothing was saved' }
$existing = ($existing | Out-String) -split '\s+'

function Save-Secret([string]$Name, [string]$Value) {
    $more = @(if ($existing -contains $Name) { '--overwrite' })
    aws ssm put-parameter --profile $AwsProfile --region $Region --name $Name --type SecureString --value $Value @more --output text | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "$Name was not saved" }
    Write-Host "$Name saved"
}

if (-not $NewConfluentKey) {
    foreach ($name in '/jobfinder/reading-db-password', '/jobfinder/collection-db-password') {
        if ($existing -contains $name) { Write-Host "$name is already there" } else { Save-Secret $name (New-RandomPassword) }
    }
}

$confluent = '/jobfinder/kafka-address', '/jobfinder/kafka-key', '/jobfinder/kafka-secret'
if (-not $NewConfluentKey -and -not ($confluent | Where-Object { $existing -notcontains $_ })) {
    Write-Host 'The Confluent key is already there: -NewConfluentKey replaces it'
    return
}

$address = (Read-Host 'Bootstrap server (pkc-....eu-north-1.aws.confluent.cloud:9092)').Trim() -replace '^SASL_SSL://', ''
if ($address -notmatch '^[a-z0-9.-]+\.confluent\.cloud:9092$') { throw 'This is not the bootstrap server of Confluent: nothing was saved' }
$key = Read-Hidden 'Confluent API key'
$secret = Read-Hidden 'Confluent API secret'

Write-Host 'Trying the key, about a minute...'
"$address`n$key`n$secret`n" | docker run --rm -i -v "${PSScriptRoot}/check-kafka.sh:/check-kafka.sh:ro" --entrypoint sh apache/kafka:4.1.1 /check-kafka.sh
if ($LASTEXITCODE -ne 0) { throw 'The key does not work yet: it was not saved. A new key can need some minutes. If it still fails, check its permissions' }

Save-Secret '/jobfinder/kafka-address' $address
Save-Secret '/jobfinder/kafka-key' $key
Save-Secret '/jobfinder/kafka-secret' $secret
if ($NewConfluentKey) {
    # A service reads the key only when it starts. The collection starts every hour, so it gets the new one on its own
    foreach ($service in 'jobfinder', 'jobfinder-reading') {
        $online = aws ecs describe-services --profile $AwsProfile --region $Region --cluster jobfinder --services $service --query "services[?status=='ACTIVE'].serviceName" --output text
        if ("$online".Trim() -ne $service) { continue }
        aws ecs update-service --profile $AwsProfile --region $Region --cluster jobfinder --service $service --force-new-deployment --query 'service.status' --output text | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "The key is saved, but $service did not restart: it still uses the old one" }
        Write-Host "$service is restarting with the new key: a few minutes"
    }
    Write-Host 'When they are back, delete the old key on Confluent'
}
