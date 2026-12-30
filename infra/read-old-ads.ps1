# Reads many ads that arrived together in blocks (first a few, then all the others) and checks every block with another model. I run it myself.
#   read-old-ads.ps1                    how far the blocks are, and what they cost. It changes nothing
#   read-old-ads.ps1 -Start             reads the next block, or goes on with the one that stopped. IT SPENDS REAL MONEY
#   read-old-ads.ps1 -Again             reads again the ads read with older instructions. IT SPENDS REAL MONEY
#   read-old-ads.ps1 -Again -Doubtful   the same, only for the ads whose old answer is probably wrong. IT SPENDS REAL MONEY
#   read-old-ads.ps1 -Failed            gives one more try to the ads that failed. IT SPENDS REAL MONEY
#   read-old-ads.ps1 -Corrections       shows the ads with a mistake that the app can correct on its own. It changes nothing
#   read-old-ads.ps1 -Correct           corrects them, also on the site. It is free
#   read-old-ads.ps1 -Prepare 1         writes the ads of block 1 (50 at most) in the folder blocks, without the answers of the app
#   read-old-ads.ps1 -Compare 1         compares the answers of the other model, and writes only the differences
#   read-old-ads.ps1 -Approve 1         block 1 went well: the next one can start
# -Yes: do not ask before spending. It works on the live site. With -Local it works on the reading on my PC.
param([switch]$Start, [switch]$Again, [switch]$Doubtful, [switch]$Failed, [switch]$Corrections, [switch]$Correct, [switch]$Yes, [int]$Prepare, [int]$Compare, [int]$Approve, [switch]$Local,
      [string]$LocalAddress = 'http://localhost:8083')
$ErrorActionPreference = 'Stop'
$utf8 = New-Object Text.UTF8Encoding($false)
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$site = if ($Local) { $LocalAddress } else { 'https://jobfinderfordevs.com' }
$where = if ($Local) { 'local' } else { 'live' }
if ($Local) {
    $password = 'local'
} else {
    # Never written on the screen. I can keep it on my PC, encrypted by Windows: only my user can read it. How to find it and save it: infra/README.md
    $saved = Join-Path $env:USERPROFILE '.jobfinder-admin'
    $typed = if (Test-Path $saved) { [IO.File]::ReadAllText($saved).Trim() | ConvertTo-SecureString } else { Read-Host 'Password of the live site' -AsSecureString }
    $password = (New-Object Net.NetworkCredential('', $typed)).Password.Trim()
    if (-not $password) { throw 'No password: nothing was done' }
}
$login = 'Basic ' + [Convert]::ToBase64String($utf8.GetBytes("admin:$password"))

function Invoke-App([string]$Method, [string]$Path, [string]$Body) {
    $request = [Net.HttpWebRequest]::Create($site + $Path)
    $request.Method = $Method
    $request.Timeout = 600000 # a big batch can take minutes to leave
    $request.Headers['Authorization'] = $login
    if ($Method -eq 'POST') {
        $bytes = $utf8.GetBytes($Body)
        $request.ContentType = 'application/json; charset=utf-8'
        $request.ContentLength = $bytes.Length
        $stream = $request.GetRequestStream(); $stream.Write($bytes, 0, $bytes.Length); $stream.Close()
    }
    $refused = $false
    try { $response = $request.GetResponse() } catch {
        $response = $_.Exception.GetBaseException().Response
        if (-not $response) { throw "$site does not answer" }
        $refused = $true
    }
    $reader = New-Object IO.StreamReader($response.GetResponseStream(), $utf8)
    $text = $reader.ReadToEnd(); $reader.Close()
    if ($refused) {
        $problem = try { ($text | ConvertFrom-Json).problem } catch { $null }
        if (-not $problem) { $problem = "error $([int]$response.StatusCode)" }
        Write-Host "Not done: $problem" -ForegroundColor Yellow
        exit 1
    }
    $text | ConvertFrom-Json
}

$next = @{
    NOT_STARTED = 'not started'; READING = 'reading, it goes on by itself'; STOPPED = 'stopped, -Start goes on from there'
    TO_CHECK = 'read, to check: -Prepare, then -Compare'; TO_APPROVE = 'checked, to approve: -Approve'; APPROVED = 'approved'
}

function Show-Block($Block) {
    $size = if ($Block.state -eq 'NOT_STARTED') { "$($Block.ads) ads" } else { "$($Block.read) ads read of $($Block.ads), $($Block.failed) failed, $($Block.gone) closed" }
    Write-Host ("Block {0}: {1}. {2}" -f $Block.number, $next[$Block.state], $size)
    Write-Host ("         spent {0:0.00} dollars, about {1:0.00} expected, never more than {2:0.00}" -f $Block.dollars, $Block.expectedDollars, $Block.maxDollars)
    if ($Block.inABatch) { Write-Host "         $($Block.inABatch) ads are at Claude now" }
    if ($Block.stopped) { Write-Host "         why it stopped: $($Block.stopped)" -ForegroundColor Yellow }
}

function Show-Again($Status) {
    Write-Host ("To read again, with the instructions of today: {0} ads, about {1:0.00} dollars, never more than {2:0.00}{3}" -f $Status.toRead, $Status.expectedDollars, $Status.maxDollars, $(if ($Status.running) { '. READING NOW' }))
    if ($Status.last) {
        Write-Host ("         last time: {0} read, {1} copied, {2} failed, {3} without an answer, {4:0.00} dollars" -f $Status.last.analyzed, $Status.last.reused, $Status.last.failed, $Status.last.noAnswer, $Status.last.dollars)
        if ($Status.last.stopped) { Write-Host "         why it stopped: $($Status.last.stopped)" -ForegroundColor Yellow }
    }
}

function Confirm-Spending {
    if ($Yes -or (Read-Host 'This spends real money. Write yes to start') -eq 'yes') { return $true }
    Write-Host 'Nothing started'
    $false
}

function Get-Folder([int]$Number) { Join-Path (Split-Path $PSScriptRoot) "blocks\$where-$Number" }

Write-Host "Site: $site"
if ($Start) {
    $block = Invoke-App GET '/analysis/blocks' | ForEach-Object { $_ } | Where-Object { $_.state -ne 'APPROVED' } | Select-Object -First 1
    if ($block) { Show-Block $block }
    if (-not (Confirm-Spending)) { return }
    Show-Block (Invoke-App POST '/analysis/blocks' '')
    Write-Host 'The ads go to Claude together. The answers usually arrive within an hour, in 24 hours at most. Run this script without parameters to see how far it is.'
} elseif ($Again) {
    $address = "/analysis/blocks/again?doubtful=$("$Doubtful".ToLower())"
    Show-Again (Invoke-App GET $address)
    if (-not (Confirm-Spending)) { return }
    Show-Again (Invoke-App POST $address '')
    Write-Host 'The ads went to Claude together. The answers usually arrive within an hour, in 24 hours at most. Run this script without parameters to see how far it is.'
} elseif ($Failed) {
    $ads = @(Invoke-App GET '/analysis/blocks/failed' | ForEach-Object { $_ })
    Write-Host "Ads that failed: $($ads.Count). One command never spends more than 0.20 dollars"
    $ads | ForEach-Object { Write-Host "  $($_.postingId)  $($_.company), $($_.title): $($_.error)" }
    if (-not $ads.Count -or -not (Confirm-Spending)) { return }
    Show-Again (Invoke-App POST '/analysis/blocks/failed' '')
} elseif ($Corrections -or $Correct) {
    $changes = @(Invoke-App $(if ($Correct) { 'POST' } else { 'GET' }) '/analysis/blocks/corrections' '' | ForEach-Object { $_ })
    Write-Host "$($changes.Count) ads $(if ($Correct) { 'corrected' } else { 'would change. Nothing was changed' })"
    foreach ($change in $changes) {
        Write-Host "  $($change.postingId)  $($change.company), $($change.title) [$($change.location)]"
        $change.changes | ForEach-Object { Write-Host "      $_" }
    }
} elseif ($Prepare) {
    $sample = Invoke-App POST "/analysis/blocks/$Prepare/sample" ''
    $folder = Get-Folder $Prepare
    New-Item -ItemType Directory -Force "$folder\ads", "$folder\answers" | Out-Null
    [IO.File]::WriteAllText("$folder\TASK.md", $sample.task, $utf8)
    foreach ($ad in $sample.ads) {
        [IO.File]::WriteAllText("$folder\ads\$($ad.id).md", "Title: $($ad.title)`nLocation: $($ad.location)`n$(if ($ad.workMode) { "Work mode on the job page: $($ad.workMode)`n" })`n$($ad.text)`n", $utf8)
    }
    Write-Host "$($sample.ads.Count) ads are ready in $folder"
    Write-Host 'Now open a new session of Claude Code, choose a model different from the one of the app, and write:'
    Write-Host "  Read $folder\TASK.md and do what it says." -ForegroundColor Cyan
} elseif ($Compare) {
    $folder = Get-Folder $Compare
    if (-not (Test-Path "$folder\answers\model.txt")) { throw "$folder\answers\model.txt is missing: the other model has not finished" }
    $model = [IO.File]::ReadAllText("$folder\answers\model.txt").Trim()
    $answers = @{}
    foreach ($file in Get-ChildItem "$folder\answers" -Filter *.json) { $answers[$file.BaseName] = [IO.File]::ReadAllText($file.FullName) }
    $result = Invoke-App POST "/analysis/blocks/$Compare/comparison?model=$([Uri]::EscapeDataString($model))" (ConvertTo-Json $answers -Compress)
    [IO.File]::WriteAllText("$folder\report.md", $result.report, $utf8)
    Write-Host "The two models agree on $($result.same) ads of $($result.ads). The others are in $folder\report.md"
    if (-not $result.complete) { Write-Host 'NOT FINISHED: some answers are missing or cannot be used, see the end of the report' -ForegroundColor Yellow }
} elseif ($Approve) {
    Show-Block (Invoke-App POST "/analysis/blocks/$Approve/approval" '')
} else {
    Show-Again (Invoke-App GET '/analysis/blocks/again')
    Invoke-App GET '/analysis/blocks' | ForEach-Object { $_ } | ForEach-Object { Show-Block $_ }
}
