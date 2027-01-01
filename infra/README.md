# JobFinder on AWS

Everything the app needs on AWS is written in these files, so it can be deleted and created again in the same way.
Nothing here is a secret: passwords and the Claude key never enter the repository. Who gets the alarms is given at launch, not written here.
Why these services: "Online: decisions" in [docs/03-v1-scope.md](../docs/03-v1-scope.md).

The first version, with one app. Today there are three services, with Kafka between them: [the diagram](../docs/07-services.md#online).

```mermaid
flowchart LR
    V[Visitor] -->|https| LB[Load balancer]
    LB --> A1[App, copy 1]
    LB -.->|only during a peak or an update| A2[App, copy 2]
    A1 --> DB[(PostgreSQL)]
    A2 -.-> DB
    A1 --> J[Greenhouse, Lever, Ashby]
    A1 --> C[Claude]
    G[GitHub Actions] -->|new version, after green tests| A1
```

## Order

Everything is in Stockholm (`eu-north-1`). Steps marked with (me) are done by hand, by the owner of the account.
The scripts use the AWS profile `jobfinder` and are run with Git Bash.

| | Step | From here it costs |
|---|---|---|
| 1 | (me) CloudFormation in the AWS console: `1-access.yaml`, name `jobfinder-access`. It creates the limited user and the two roles. Then, from CloudShell, the access key of the user, saved on the PC with `aws configure --profile jobfinder` | nothing |
| 2 | `infra/2-spending-alert.sh me@example.com <credits> <from> <to> <month>`: the emails about the spending | nothing |
| 3 | (me) `powershell -ExecutionPolicy Bypass -File infra\save-secrets.ps1`: two random passwords and the Claude key, checked before it is saved. Later, `-NewClaudeKey` replaces the Claude key and restarts the reading | nothing |
| 4 | `aws cloudformation deploy --profile jobfinder --stack-name jobfinder-foundation --template-file infra/3-foundation.yaml --parameter-overrides DomainName=example.dev Email=me@example.com` | about 15 dollars a month |
| 5 | (me) Confirm the email from AWS, and write the four name servers (output of step 4) in the site where the domain was bought | |
| 6 | (me) On GitHub, Settings, Secrets and variables, Actions, Variables: `AWS_DEPLOY_ROLE` = output of step 1. Then run the CI workflow: it publishes the first version | |
| 7 | `infra/copy-database.sh`: my local database goes online, with the postings already read | a few cents, once |
| 8 | `infra/deploy-app.sh`: certificate, load balancer, app | about 59 dollars a month in total |

The other two services come after, with their own order: [docs/07-services.md](../docs/07-services.md#the-order-on-the-day).

After that, every push to main with green tests goes online on its own. If the new version does not start, the old one stays.
If it starts but its pages do not work, the old one comes back: [how](#after-every-update).

## After every update

AWS only asks a new version if it is ready. So `.github/put-online.sh` also opens the main pages of the live site, with `.github/check-site.sh`: home, lists, a filter, a city, an ad.
If one of them does not work five times in a row, in about a minute, the version before comes back, the job on GitHub ends in red and GitHub sends an email.

- **It happens before the reading and the collection change**, so the three services are never left with versions that do not know each other.
- **It needs no new permission:** going back is the same command as going on, with the number of the version before. For this reason it is not made with the alarms of AWS, which need new permissions and
  a lot of visitors to notice something.
- **If the pages did not work before the update either, the new version stays.** It can be the correction, and the version before would not help.
- **The database does not go back.** So a migration must leave the version before able to work: first the code stops using a column, and only a later update deletes it.
  It was already needed, because during an update the two versions work together.
  Tried on a PC: the version from before the last migration starts and shows its pages on the migrated database.
  If the version before does not start any more, the new one stays online and the error says it.
- **What is broken stays online for about five minutes:** the check, and the start of the version before. Rejected: opening the pages of the new version before the visitors get it. It needs a second group of
  copies on AWS, and few updates would need it.
- After an update that went back, main still has the broken version: the next push goes online only if it works.
- By hand, on any address: `bash .github/check-site.sh https://jobfinderfordevs.com`. It changes nothing and does not count as a visit.
- The scripts are tried with a made-up AWS and a made-up site (`PutOnlineTest`), and the check on the real pages with a made-up ad (`CheckSiteTest`): a page that changes too much for the check fails there,
  and not online. On the real AWS going back has not happened yet.

## Login with Google and GitHub

The site asks Google and GitHub who the user is, so each of them must know the site. One app for each, registered by hand by the owner:

| | Address to write there | Asked permissions |
|---|---|---|
| Google (Web application client) | `https://jobfinderfordevs.com/login/oauth2/code/google` | openid, email, profile |
| GitHub (OAuth app) | `https://jobfinderfordevs.com/login/oauth2/code/github` | user:email |

1. (me) `powershell -ExecutionPolicy Bypass -File infra\save-login-keys.ps1`: asks for the four keys without showing them, tries them, and saves them only if they work.
   Run again, it replaces them and restarts the app.
2. `infra/deploy-app.sh`: gives the keys to the app. It stops if one is missing, because the new copy would not start.

Without the keys there is no login and no "Hide", and "Apply" only opens the ad. The rest of the site works.

To try it on a PC: `powershell -ExecutionPolicy Bypass -File infra\try-login.ps1` opens the site on `http://localhost:8081` with made-up ads, a fake Google and a
fake GitHub, and a database of its own. With `-RealKeys` it uses the real ones, with keys made for `http://localhost:8081/login/oauth2/code/google` and `/github`.

## A local database from before the three services

Only for a PC that ran the app when it was one service (before 28 December 2026): its ads and readings are moved to the databases of the collection and of the reading, once.
Nothing is deleted from the old one, and nobody pays Claude. With PostgreSQL on:

1. `docker exec -i jobfinder-postgres-1 psql -U jobfinder < infra/local-databases.sql` makes the two databases.
2. Start the site, then the reading, then the collection with `-Dspring-boot.run.arguments=--jobfinder.sync.automatic=false`: they create or update their tables, and nothing is downloaded.
3. `infra/move-data.sh --local`

## What it costs

730 hours a month, two copies of the app, prices of 30 December 2026 without VAT:

| | Dollars a month |
|---|---|
| App (two copies, each with half a processor and 1 GB) | 31.7 |
| Load balancer | 17.5 |
| 4 public addresses | 14.6 |
| Database (machine 11.7, 20 GB of disk 2.4) | 14.1 |
| Domain addresses | 0.5 |
| **Total**, without the other two services and Kafka (about 25 more) | **about 78** |

Log, images and backups should stay under 1 dollar. A third copy costs about 20 dollars a month (with its address), only for the time it is on.

## Emails that warn me

| | When |
|---|---|
| Site down | for 3 minutes no copy of the app has answered |
| Error in the log | the app wrote an ERROR, for example a company that fails for 3 days, a page that does not open, or a login refused by Google or GitHub |
| Database almost full | less than 2 GB left out of 20 |
| Credits | most of them are used |
| Spending | a month costs more than expected |
| Spending in one day | a day costs more than expected |

## When the Claude key expires

The key lasts 30 days. Anthropic sends an email to who created it, before it expires. Then:

1. Create a new key in the Claude Console.
2. Run `powershell -ExecutionPolicy Bypass -File infra\save-secrets.ps1 -NewClaudeKey`: it checks the key, saves it and restarts the reading.

If it expires anyway, the site stays on but new jobs are not read. When Claude refuses the new ads
the app writes an ERROR, and the ERROR sends me an email.

## What was checked, and what was not

- Checked without an AWS account: the templates with cfn-lint, the official checker, for this region; the whole sequence on a fake AWS on my PC
  (moto); the database copy on a real PostgreSQL, and the app started on the copied data.
- Checked on the real AWS, at the first launch (27 December 2026): the permissions of the limited
  user (AWS refuses it users, keys, costs, plan and other regions), Fargate and the load balancer on the Free plan, https with the real domain,
  the first version published by GitHub, the copy of the database, the commands refused without the password, the filters of each visitor kept
  apart, the "site down" email, and an update with the app online: the site was called every second and always answered.
- Not checked yet: a second copy started by a peak, and the return to the old version when a new one does not start.

## Turning it off

- To stop paying for the app and keep the data: `aws cloudformation delete-stack --profile jobfinder --stack-name jobfinder-app`.
  The database stays on, and `deploy-app.sh` brings the app back.
- To remove everything: first turn off the deletion protection of the database, then delete `jobfinder-foundation`. AWS keeps a last copy of the data.

## Reading new ads by hand

Nothing is read on its own: new ads reach the site only after a command. This one reads the newest ads that are waiting, one at a time, and asks how many.
Each one costs about 0.023 dollars. At most 150 a day, counting also the comparison of the models (blocks, `-Again` and `-Failed` are not counted).

```powershell
& {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $n = 0
    if (-not [int]::TryParse((Read-Host 'How many ads (1 to 150)'), [ref]$n) -or $n -lt 1 -or $n -gt 150) { Write-Host 'Nothing started'; return }
    if ((Read-Host ("About {0:0.00} dollars. Write yes" -f ($n * 0.023))) -ne 'yes') { Write-Host 'Nothing started'; return }
    $saved = "$env:USERPROFILE\.jobfinder-admin"
    $secret = if (Test-Path $saved) { (Get-Content $saved -Raw).Trim() | ConvertTo-SecureString } else { Read-Host 'Password of the live site' -AsSecureString }
    $login = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes('admin:' + (New-Object Net.NetworkCredential('', $secret)).Password.Trim()))
    Invoke-RestMethod -Method Post -Uri "https://jobfinderfordevs.com/analysis?limit=$n" -Headers @{ Authorization = "Basic $login" } -TimeoutSec 1700
}
```

- No ad gets an answer (`noAnswer`): the Claude key has probably expired or the account has no credit ([the key](#when-the-claude-key-expires)).
- The command ends with an error after a long wait: the reading is still going on, do not start it again.

There is no command to stop it, and closing the window does not: stop the task of the reading. AWS starts a new one, which reads nothing on its own.
The ads already read stay.

```powershell
$env:AWS_PROFILE = 'jobfinder'; $env:AWS_REGION = 'eu-north-1'; $env:AWS_PAGER = ''
$task = aws ecs list-tasks --cluster jobfinder --service-name jobfinder-reading --query 'taskArns[0]' --output text
aws ecs stop-task --cluster jobfinder --task $task --query 'task.desiredStatus' --output text
```

Blocks, `-Again` and `-Failed` (below) are different: their ads go to Claude all together, and they are paid also if the reading stops. After a restart a block goes on.

## Reading many ads in blocks

The ads that arrive all together, like the old ones and the ones that a wider title filter lets in, are read in blocks ([rules and costs](../docs/04-domain-model.md#rules)). One script does everything, on the live site.
With `-Local` it works on the reading on my PC.

On the live site it asks for the password, which does not appear while typing. The AWS user of the scripts cannot read it, on purpose:
I read it in CloudShell, the terminal inside the AWS site, where I am the owner of the account.

```bash
aws ssm get-parameter --region eu-north-1 --name /jobfinder/admin-password --with-decryption --query Parameter.Value --output text
```

To type it only once, I save it on my PC, encrypted by Windows: only my user on this PC can open it, and the script finds it there.

```powershell
Read-Host 'Password of the live site' -AsSecureString | ConvertFrom-SecureString | Set-Content "$env:USERPROFILE\.jobfinder-admin"
```

| Step | Command | Cost |
|---|---|---|
| How far it is | `powershell -ExecutionPolicy Bypass -File infra\read-old-ads.ps1` | nothing |
| The instructions changed: read again the ads already read | the same with `-Again` | about 0.0115 dollars each, up to 15 dollars (750 ads) for each command. It asks for a yes |
| Only the ads whose old answer is probably wrong: the work mode is not the one of the job page, or the job is for an architect | the same with `-Again -Doubtful` | the same for each ad |
| Some ads failed for a mistake of ours, now corrected: one more try | the same with `-Failed` | about 0.0115 dollars each, up to 0.20 dollars. It asks for a yes |
| The known mistakes in the ads already read (place, languages, "must already live there", "open to relocation") | the same with `-Corrections`: only shows them. `-Correct` corrects them | nothing |
| 1. Read the next block | the same with `-Start` | the block, up to its maximum. It asks for a yes |
| 2. Prepare the check of block 1 | `-Prepare 1`: writes the ads in the folder `blocks`, without the answers of the app | nothing |
| 3. The other model answers | a new session of Claude Code with another model (Sonnet): `Read ...\TASK.md and do what it says`. Or Claude Code starts 3 helpers with that model, each on a third of the ads: they work only in that folder, and never see the answers of the app | the Claude Code plan |
| 4. Compare | `-Compare 1`: writes `report.md`, only with the ads where the two do not agree. I read those ads and decide who is right | nothing |
| 5. The block went well | `-Approve 1`: now the next one can start | nothing |

The ads go to Claude in batches: the answers usually arrive within an hour, in 24 hours at most. An update can go online in the meantime: the reading restarts and goes on with the same batch.

To read again the ads already read, without copying the password, one line in CloudShell is enough:

```bash
P=$(aws ssm get-parameter --region eu-north-1 --name /jobfinder/admin-password --with-decryption --query Parameter.Value --output text); curl -sS -u "admin:$P" -X POST https://jobfinderfordevs.com/analysis/blocks/again
```

The answer says how many ads and the maximum in dollars. The end is in the log of the reading (`/jobfinder/reading`): `Batch ... finished`, with the cost.

## Three services and Kafka

Online since 28 December 2026. The order and what was checked: [docs/07-services.md](../docs/07-services.md#the-order-on-the-day).

| File | What it does |
|---|---|
| `save-service-passwords.sh` | (me, from CloudShell) Makes up the passwords of the two databases and of Kafka, and the certificate of its server. It saves them without showing them |
| `6-kafka.yaml`, `deploy-kafka.sh` | The server of Kafka. Run again, it deletes the server and makes it from zero: for a new version, a broken server or a full disk. No ad is lost |
| `create-databases.sh` | The databases of the reading and of the collection, each with its own user |
| `5-services.yaml`, `deploy-services.sh` | The reading and the collection. `--on` and `--off` turn on and off the clock of the collection |
| `move-data.sh` | Once: ads and readings go from the database of the site to the other two |

To sync now, without waiting for 07:00 or 19:00: in the AWS console, ECS, cluster `jobfinder`, "Run new task" with `jobfinder-collection`, and `JOBFINDER_SYNC_EVERYTHING` = `true`
among the environment variables.

The log of Kafka is in the log group `/jobfinder/kafka`. If the server does not start, its own log is in `aws ec2 get-console-output`.
The alternative is [Confluent Cloud](confluent.md).
