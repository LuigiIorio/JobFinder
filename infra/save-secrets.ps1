# Saves the three secrets of the app in the protected store of AWS (Parameter Store). I run it myself, once.
# Two passwords are made up here and never shown. The Claude key is typed by hand, and does not appear while typing.
# A secret that already exists is not touched.
param([string]$AwsProfile = 'jobfinder', [string]$Region = 'eu-north-1')
$ErrorActionPreference = 'Stop'

function New-RandomPassword {
    $bytes = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $_.ToString('x2') })
}

$existing = aws ssm describe-parameters --profile $AwsProfile --region $Region --query 'Parameters[].Name' --output text
if ($LASTEXITCODE -ne 0) { throw 'AWS did not answer: nothing was saved' }
$existing = ($existing | Out-String) -split '\s+'

function Save-Secret([string]$Name, [scriptblock]$Value) {
    if ($existing -contains $Name) { Write-Host "$Name is already there"; return }
    aws ssm put-parameter --profile $AwsProfile --region $Region --name $Name --type SecureString --value (& $Value) --output text | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "$Name was not saved" }
    Write-Host "$Name saved"
}

Save-Secret '/jobfinder/db-password' { New-RandomPassword }
Save-Secret '/jobfinder/admin-password' { New-RandomPassword }
Save-Secret '/jobfinder/anthropic-api-key' {
    $typed = Read-Host 'Claude API key' -AsSecureString
    (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
}
