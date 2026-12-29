# Saves the three secrets of the app in the protected store of AWS (Parameter Store). I run it myself.
#   save-secrets.ps1                 the first time. A secret that already exists is not touched
#   save-secrets.ps1 -NewClaudeKey   replaces only the Claude key, for example before it expires, and restarts the reading
# Two passwords are made up here and never shown. The Claude key is typed by hand, and does not appear while typing.
param([string]$AwsProfile = 'jobfinder', [string]$Region = 'eu-north-1', [switch]$NewClaudeKey)
$ErrorActionPreference = 'Stop'

function New-RandomPassword {
    $bytes = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $_.ToString('x2') })
}

function Read-ClaudeKey {
    $typed = Read-Host 'Claude API key' -AsSecureString
    $key = (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
    # The list of the models is free: it only tells whether the key works
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    try {
        Invoke-RestMethod 'https://api.anthropic.com/v1/models' -Headers @{ 'x-api-key' = $key; 'anthropic-version' = '2023-06-01' } | Out-Null
    } catch {
        if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 401) {
            throw 'Claude refuses this key (expired, or not copied whole): it was not saved'
        }
        throw "Claude did not answer, the key was not saved: $($_.Exception.Message)"
    }
    $key
}

$existing = aws ssm describe-parameters --profile $AwsProfile --region $Region --query 'Parameters[].Name' --output text
if ($LASTEXITCODE -ne 0) { throw 'AWS did not answer: nothing was saved' }
$existing = ($existing | Out-String) -split '\s+'

function Save-Secret([string]$Name, [scriptblock]$Value, [switch]$Replace) {
    if ($existing -contains $Name -and -not $Replace) { Write-Host "$Name is already there"; return }
    $more = @(if ($Replace) { '--overwrite' })
    aws ssm put-parameter --profile $AwsProfile --region $Region --name $Name --type SecureString --value (& $Value) @more --output text | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "$Name was not saved" }
    Write-Host "$Name saved"
}

if (-not $NewClaudeKey) {
    Save-Secret '/jobfinder/db-password' { New-RandomPassword }
    Save-Secret '/jobfinder/admin-password' { New-RandomPassword }
    Save-Secret '/jobfinder/anthropic-api-key' { Read-ClaudeKey }
    return
}

Save-Secret '/jobfinder/anthropic-api-key' { Read-ClaudeKey } -Replace
# Only the reading talks to Claude, and it reads the key only when it starts. It is off for a minute, and no ad is lost
$online = aws ecs describe-services --profile $AwsProfile --region $Region --cluster jobfinder --services jobfinder-reading --query "services[?status=='ACTIVE'].serviceName" --output text
if ("$online".Trim() -ne 'jobfinder-reading') { Write-Host 'The reading is not online: it will use this key when it starts'; return }
aws ecs update-service --profile $AwsProfile --region $Region --cluster jobfinder --service jobfinder-reading --force-new-deployment --query 'service.status' --output text | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'The key is saved, but the reading did not restart: it still uses the old one' }
Write-Host 'The reading is restarting with the new key: a few minutes'
