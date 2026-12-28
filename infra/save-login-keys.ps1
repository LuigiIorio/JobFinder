# Saves the keys of the login (Google and GitHub) in the protected store of AWS (Parameter Store). I run it myself.
# The keys do not appear while typing, and each pair is tried with Google or GitHub before it is saved.
# Run it again to replace them: the app restarts on its own if it already uses them.
param([string]$AwsProfile = 'jobfinder', [string]$Region = 'eu-north-1', [string]$Site = 'https://jobfinderfordevs.com')
$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Read-Key([string]$Name) {
    $typed = Read-Host $Name -AsSecureString
    $key = (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
    if (-not $key -or $key -match '\s') { throw "${Name}: empty, or not copied well. Nothing was saved" }
    $key
}

# Asks for a login with a made-up code: the answer is always no, but the reason tells whether the keys are right
function Get-Refusal([string]$Address, [string]$Id, [string]$Secret, [string]$Provider) {
    $question = @{ client_id = $Id; client_secret = $Secret; code = 'made-up'; grant_type = 'authorization_code'
        redirect_uri = "$Site/login/oauth2/code/$Provider" }
    try {
        (Invoke-RestMethod $Address -Method Post -Body $question -Headers @{ Accept = 'application/json' }).error
    } catch {
        if (-not $_.Exception.Response) { throw "$Provider did not answer, nothing was saved: $($_.Exception.Message)" }
        $text = $_.ErrorDetails.Message
        if (-not $text) { $text = (New-Object IO.StreamReader($_.Exception.Response.GetResponseStream())).ReadToEnd() }
        try { ($text | ConvertFrom-Json).error } catch { "http $([int]$_.Exception.Response.StatusCode)" }
    }
}

$googleId = Read-Key 'Google client ID'
if ($googleId -notlike '*.apps.googleusercontent.com') { throw 'The Google client ID ends with .apps.googleusercontent.com: this is something else. Nothing was saved' }
$googleSecret = Read-Key 'Google client secret'
$refusal = Get-Refusal 'https://oauth2.googleapis.com/token' $googleId $googleSecret 'google'
if ($refusal -eq 'redirect_uri_mismatch') { throw "In Google the address $Site/login/oauth2/code/google is missing. Nothing was saved" }
if ($refusal -ne 'invalid_grant') { throw "Google refuses these keys ($refusal). Nothing was saved" }
Write-Host 'Google: the keys are right'

$gitHubId = Read-Key 'GitHub client ID'
$gitHubSecret = Read-Key 'GitHub client secret'
$refusal = Get-Refusal 'https://github.com/login/oauth/access_token' $gitHubId $gitHubSecret 'github'
if ($refusal -eq 'redirect_uri_mismatch') { throw "In GitHub the address $Site/login/oauth2/code/github is missing. Nothing was saved" }
if ($refusal -ne 'bad_verification_code') { throw "GitHub refuses these keys ($refusal). Nothing was saved" }
Write-Host 'GitHub: the keys are right'

$keys = [ordered]@{ 'google-client-id' = $googleId; 'google-client-secret' = $googleSecret
    'github-client-id' = $gitHubId; 'github-client-secret' = $gitHubSecret }
foreach ($name in $keys.Keys) {
    aws ssm put-parameter --profile $AwsProfile --region $Region --name "/jobfinder/$name" --type SecureString --value $keys[$name] --overwrite --output text | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "/jobfinder/$name was not saved: run the script again" }
    Write-Host "/jobfinder/$name saved"
}

# The app reads the keys only when it starts
$task = aws ecs describe-services --profile $AwsProfile --region $Region --cluster jobfinder --services jobfinder --query "services[?status=='ACTIVE'].taskDefinition | [0]" --output text
$used = if ("$task".Trim() -notin '', 'None') {
    aws ecs describe-task-definition --profile $AwsProfile --region $Region --task-definition "$task".Trim() --query "taskDefinition.containerDefinitions[0].secrets[?name=='GOOGLE_CLIENT_ID'].name" --output text
}
if ("$used".Trim() -ne 'GOOGLE_CLIENT_ID') { Write-Host 'Done. The site does not use them yet: infra/deploy-app.sh turns the login on'; return }
aws ecs update-service --profile $AwsProfile --region $Region --cluster jobfinder --service jobfinder --force-new-deployment --query 'service.status' --output text | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'The keys are saved, but the app did not restart: it still uses the old ones' }
Write-Host 'The app is restarting with the new keys: a few minutes'
