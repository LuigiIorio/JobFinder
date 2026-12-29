# Services and Kafka

How JobFinder goes from one app to three services that talk through Kafka. Decided on 28 December 2026.
Why, in one line: to keep the services apart, so each one can be updated, stopped and restarted without touching the others, and a new service can read everything again from the beginning.

## The three services

```mermaid
flowchart LR
    J[Greenhouse, Lever, Ashby, Teamtailor, Personio] --> C[Collection]
    C -->|ads| K[[Kafka]]
    K -->|ads| R[Reading]
    R <--> A[Claude]
    R -->|readings| K
    K -->|ads, readings| S[Site]
    V[Visitor] --> S
```

| Service | What it does | Its tables |
|---|---|---|
| Collection | Downloads the ads, drops the ones that are not for us, notices what is new, changed or closed. Then it turns itself off | company, job_posting |
| Reading | Keeps its own list of the ads to read, has Claude read them, respects the limits | reading, analysis_day, reading_block, reading_block_posting, reading_batch, reading_batch_posting, and the ones of the quality check |
| Site | Shows the ads with the filters, and keeps accounts and marked jobs | its own copy of company and job_posting, analysis, reading_status, account, saved_job |

In the code each one is a module of Maven (`collection`, `reading`, `site`), and `common` has what they share, first of all the messages.
No module can use the code of another one: they know only `common`.

## Decisions

The rule behind all of them: spend little, and between two valid solutions take the simplest one to explain.

- **Three services, and the collection is on only when it is needed** (about 14 dollars a month more).
  Why: a clean split, at almost the price of two services. The collection works a few minutes a day.
  Accepted downside: one more thing that turns it on, and an alarm if it does not start.
  Rejected: three services always on (26 dollars, mostly for a collection that does nothing) and two services, with the site and the collection together
  (13 dollars, but a failure of the collection could still touch the site).
- **One database for each service, all on the same machine** (0 dollars).
  Why: every service has its own data, as in real microservices, without paying three machines.
  Accepted downside: the site keeps a copy of the ads, which can be some seconds late. If the machine stops, all three stop.
  Rejected: one shared database (the simplest, but a change in a table can break two services) and one machine for each (about 14 dollars more each).
- **Kafka online on a small server of ours on AWS (EC2), in Docker on my PC and in the tests** (about 11 dollars a month: server 6.3, address 3.7, disk 0.8).
  Why: it is the cheapest one that we can have now, and it stays next to the services, on the same private network.
  Accepted downside: one server, so if it stops the new ads wait. It takes care of itself (below), and it can be made again from zero with one command.
  The first choice was **Confluent Cloud** (0 dollars, then cents for the data, and somebody else keeps it running), but on 28 December 2026 it did not accept new accounts.
  It stays the alternative: only the address, the password and two lines of settings change ([how](../infra/confluent.md)).
  Rejected: a container on Fargate (19.50 dollars, and it empties at every restart) and MSK, the Kafka of AWS (71 dollars, and it needs the paid plan of AWS).
- **If the reading stops while Claude is answering, the ad is read again on its own**, as today.
  Why: the simplest, and no ad waits for me. Accepted downside: that one ad can be paid twice, about 2 cents each time.
  Rejected: leaving it to me (never paid twice, but it waits).
  Changed on 28 December 2026, for the ads that nobody is waiting for: they go to Claude in batches ([rules](04-domain-model.md#rules)). Half the price, and after a restart
  the reading collects the answers already paid. It was left out before because the reading had to be rewritten and the answers can take 24 hours: with 2,700 ads to read, 30 dollars less are worth it.
- **Online as soon as it is ready.** Why: it must be there before the post on LinkedIn.
  Accepted downside: about 25 dollars more a month. Rejected: only on my PC (I could not say "in production") and later.

## How it works

- **What travels.** Three topics: `jobfinder.companies` (how the sync of a company is going), `jobfinder.postings` (an ad as it is now, with its text, open or closed)
  and `jobfinder.readings` (what Claude found in it). A message is a picture of the whole thing, not "what changed": whoever gets it needs nothing else,
  and getting it twice does no harm.
- **No ad is lost.** The collection counts, next to each ad, how many times it changed and which of these changes it has sent. After every sync it sends the ads
  with something new, and writes it down only when Kafka says "I have it". If Kafka is down the ad stays to be sent, and it goes at the next start, within an hour. The reading does the same with its answers.
  This is called the outbox pattern; here the outbox is two columns, not one more table.
- **No ad is paid twice.** The reading has one row for each ad, with the version of the text. A message with a version it already has changes nothing.
  The only gap is the one decided above: Claude has answered, and the answer is not saved yet.
- **Why the reading has a list and does not read straight from Kafka.** Kafka gives the messages in order of arrival. Our rules want the newest first, 50 a day, and the blocks.
  So Kafka delivers, and the list decides.
- **An ad that changes while Claude reads it.** The answer is saved for the old text, and the new text waits its turn. So the collection and the reading do not wait for each other any more.
- **The order of the messages does not matter for the site.** Ads and answers are on different topics, so an answer can arrive before its ad, or before the new text of the ad.
  The site keeps what it cannot show yet (`reading_status`) and joins it when the rest arrives. The result is the same in any order, and also if everything arrives twice.
- **An open ad sends no message at every sync.** It would be 1,600 messages twice a day to say "still there". The company says when its last good sync was, and that holds for all its open ads.
- **When it reads.** The reading sends the new ads to Claude at 08:15 and 20:15, 75 minutes after each download starts. It does not know when a sync ends,
  and with Teamtailor and Personio it takes about 45 minutes.
- **If Kafka is lost with its disk, nothing is lost.** Every Kafka has an id. The collection and the reading keep in their database the id of the one that got their messages. When another one
  answers, it is empty: they create the topics and send everything again, at their next check, within an hour. The databases are the truth, Kafka only carries.
  Why: so the disk needs no copies, and "delete the server and make it again" solves every problem. Accepted downside: some thousands of messages that the site already knows, twice.
- **Kafka keeps the last message of every ad, forever** (a "compacted" topic). A service that starts from zero reads the topic from the beginning and has all the ads.
- **One partition for each topic.** All the messages stay in order, and the numbers are tiny. Accepted downside: only one copy of a service works on a topic at a time.

## If something stops

| What stops | What happens |
|---|---|
| The collection, halfway | The company in progress is undone and tried again. The ads not sent yet go at the next check |
| Kafka | The ads and the answers wait in the database, and an ERROR sends me an email. They go when it is back |
| The reading | The messages wait in Kafka. Its list and its limits are in the database, so it goes on from there |
| The site | The other two go on. The ads and the answers wait in Kafka |
| The server of Kafka, for good | A new one is made from zero, and the services send everything again on their own |
| Kafka, while a service starts | It starts anyway: the site shows the ads it already has |
| The database | Everything that uses it stops, and the messages are tried again until it is back |
| A message that cannot be used | Tried 3 more times, then left out with an ERROR, so it does not block the ones after it |

## Online

**Online since 28 December 2026.** It costs about 25 dollars a month more than one app: 14 for the services and 11 for Kafka.

```mermaid
flowchart LR
    V[Visitor] -->|https| LB[Load balancer]
    LB --> S[Site, always on]
    LB -->|only my commands| R[Reading, always on]
    T[Clock, every hour] -->|turns on| C[Collection, some minutes]
    S <--> K[[Kafka, a small server]]
    R <--> K
    C --> K
    S --> D1[(site)]
    R --> D2[(reading)]
    C --> D3[(collection)]
```

The three databases are on the same machine, each with its own user and password: who enters one cannot enter the others.

- **The ads are downloaded only at 07:00 and 19:00**, as always. The collection starts every hour for two other reasons: to try again the companies that failed, and to send the
  messages that could not be sent. If there is nothing to do it turns itself off at once. A company that was never counted or synced is synced at the first start.
- **An alarm if the collection has not finished for 3 hours.** Why: a service that is off most of the time can stay off without anybody noticing.
  Its last log line, `Collection finished`, is what the alarm counts.
- **An alarm if the reading does not answer for 10 minutes.** An ERROR of any of the three sends the same email as today.
- **When the reading is updated, the old copy stops before the new one starts.** Why: never two copies that read the same ad. The messages wait in Kafka for a minute.
- **The addresses of my commands do not change:** the load balancer sends `/analysis` to the reading. `/analyses` shows facts, so it stays in the site. `/sync` is gone: a sync by hand is a start of the
  collection (with `jobfinder.sync.everything=true` it takes all the companies).
- **The server of Kafka** (`infra/6-kafka.yaml`): the smallest one that the Free plan allows (1 GB of memory, Kafka uses about 400 MB), with a disk of 10 GB.
  - Closed to the internet: only the three services can call it, with a password, on an encrypted connection. Nobody can enter the server, not even me: its log is on AWS.
  - A message is on the disk before Kafka says "I have it", so a power cut loses nothing.
  - It starts again on its own after a crash, and if the machine under it breaks AWS moves it. Every Sunday at 03:30 (UTC) it installs the updates of the system and restarts. A new version of Kafka
    is a change of number and `infra/deploy-kafka.sh`, which makes the server again from zero.
  - An email if it does not answer for 15 minutes, and one if the disk is full for more than 80%.
- **One password of Kafka for the three services.** Why: they are all mine, and one is simpler than three.
  Accepted downside: if it is stolen, all the messages can be read and written, but only from inside our network. They are public ads, and there is no user data in them.

### The order on the day

Done on 28 December 2026, from 15:51 to 16:38.

Between 07:00 and 19:00, never while a block is being read. The site never stops, and nobody pays Claude.

| | Who | Step | How to go back |
|---|---|---|---|
| 0 | me | The keys of the login, saved on 28 December 2026. The login is already on | |
| 1 | me | One line in CloudShell: it updates `1-access.yaml` (new permissions, and the role of the Kafka server) and runs `infra/save-service-passwords.sh`, which makes up the passwords and saves them without showing them | Nothing to do: they are only permissions and passwords |
| 2 | Claude Code | A manual copy of the database, `3-foundation.yaml` again (it keeps the images of three services), then `infra/create-databases.sh` | Nothing to do: the new databases are empty |
| 3 | Claude Code | `infra/deploy-kafka.sh`: the server of Kafka. From here it costs | Delete the stack `jobfinder-kafka` |
| 4 | Claude Code, after my yes | Merge and push. GitHub publishes the three images and puts the new site online, with the same ads as before. From here nobody downloads ads until step 8 | The previous version of the site: tried, it works on the changed tables |
| 5 | Claude Code | `infra/deploy-app.sh`: the site connects to Kafka, and loses the Claude key | The same as step 4 |
| 6 | Claude Code | `infra/deploy-services.sh`: the reading on, the collection ready with its clock off | Delete the stack `jobfinder-services` |
| 7 | Claude Code | `infra/move-data.sh`: ads and readings in the new databases, with the same numbers. The site is only read | Empty the two new databases and do it again |
| 8 | Claude Code | `infra/deploy-services.sh --on`: the collection starts, and sends everything to the other two once | `--off`: the site stays online with the ads it has |
| 9 | both | Checks: the same jobs on the site, the emails, a new ad after 19:00 | |

After step 8 the way back is no longer the old version: the new ads have no number of the job board in the site, so the old app would save them twice. If something is wrong the clock goes off,
the site stays online, and the problem is fixed. The copy of step 2 is the last resort.

### Checked, and not

- Checked on my PC on 28 December 2026, for free, with 1,610 real ads collected by the old app and made-up readings: the whole order above, without AWS.
  154 companies and 1,610 ads moved in 2 seconds. After everything was sent again, the ads, the facts, the marks of the users and the home page were identical; only one company had a newer date, because its
  sync was really tried again.
  Repeated after the last changes of the site, from the version that is online today, with 1,600 made-up ads: everything identical.
  A second run of the move is refused. The new site starts also with Kafka down, in 16 seconds. The old version starts again on the changed database.
- The server of Kafka, checked on my PC on the same day: its real start script on the same system (Amazon Linux), with 1 GB of memory, a made-up store for the passwords, and 1,600 made-up ads.
  Server killed in the middle of the sending: the ads already taken were still there, Kafka came back on its own, and the others went at the next run.
  Server deleted with its disk, while the site had not read 200 changed ads yet: a new one was made, everything was sent again, and the databases were identical.
- Checked before: the files with the official checker; the two databases on a real PostgreSQL (each user enters only its own); the services on a fake AWS.
- Checked online, on the day of the launch: 154 companies, 1,656 ads and 100 readings moved; the ads of the site and of the collection identical after they went through Kafka; the same jobs on
  the home page; the site called every second for the whole launch, and it always answered; the Kafka server cannot be reached from the internet; no alarm on.
- The clock started the collection on its own at 17:00, and the 100 readings went through Kafka at 17:10: the site got them all. The login was tried by me with Google and GitHub.
- The first download with the three services, on 28 December 2026 at 19:00: finished at 19:03. 153 companies out of 154 answered; ResearchGate gave 404, as it already did in the morning.
  2 new ads, 2 changed, 1 closed: 5 messages, all arrived. Afterwards the ads of the site and of the collection were identical (1,658, of which 1,612 open), the reading had the same numbers
  with the 2 new ones in its list, nothing was left to send, and no alarm was on.
- Two things went wrong on the day, without effects on the site. The tests on GitHub failed once and passed the second time, with the same code: now the page of the run names the failed test.
  Step 6 needs step 5 finished: started together, AWS cancelled it, and it was done again.
- Not checked online: a Kafka server lost with its disk (tried only on my PC), its Sunday updates, and the emails of the new alarms.

## On Kubernetes

Decided on 29 December 2026. **Online JobFinder runs on ECS, not on Kubernetes.** On Kubernetes it runs on my PC and in a check on GitHub, in a small cluster made with kind.
Why: the smallest setup that really works, for 0 dollars. Accepted downside: a second way to start them, to keep working.
Not done: Kubernetes online. On AWS (EKS) the cluster alone costs about 73 dollars a month, before running anything.

The files are in `k8s/`: plain Kubernetes files, without Helm.

| | |
|---|---|
| Site | Two copies. An update starts a new copy, waits until it is ready, and only then stops an old one. Kubernetes checks each copy and starts it again if it is stuck |
| Reading | One copy, and in an update the old one stops first, like online |
| Collection | A CronJob, every hour, like the clock online |
| Kafka and PostgreSQL | One copy each, with a disk. Three databases with three users, made by the same file used on AWS |
| Passwords | Made up at the first start and kept in a Secret of the cluster: never in the repository |

- **The cluster on my PC is off**, because it uses about 3 GB of memory. To turn it on again, with Docker on, from the folder of the project in PowerShell (about 4 minutes):
  `& "C:\Program Files\Git\bin\bash.exe" k8s/local/start.sh`
- `bash k8s/local/start.sh` starts everything on http://localhost:8090. `bash k8s/local/check.sh` checks that the site answers, also while a copy stops and during an update; with `--ad` it also follows
  an ad from the job board to the site. `kind delete cluster --name jobfinder` deletes everything.
- It never spends money: the reading talks to a made-up Claude, which says the same about every ad.
- The collection downloads two companies instead of 7,000: more would only be a useless load on the job boards.
- The check on GitHub (`kubernetes.yml`) starts only when the Kubernetes files change, or by hand. It is separate from the one that puts the app online, so it cannot stop it.
- Different from online: no https, no login with Google and GitHub, and Kafka without a password, because it can be reached only from inside the cluster.
- Checked on my PC on 29 December 2026: two companies downloaded, their ads on the site, five of them read by the made-up Claude, and no request lost while a copy stopped and during an update.
  One copy at a time: a computer that breaks was not tried, because here there is only one. The check on GitHub passed on the same day, in less than 3 minutes

## After the launch

The site still has the tables and columns that belong to the other two now (reading_block, analysis_day, the ones of the quality check, external_id...). They are deleted some days later, with a migration
of its own: until then they are the way back.
