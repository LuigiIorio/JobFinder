# Services and Kafka

How JobFinder goes from one app to three services that talk through Kafka. Decided on 28 December 2026.
Why, in one line: to keep apart the parts that fail and change for different reasons, and to learn it on a real app. Not for the traffic: about 10 useful ads a day do not need Kafka.

## The three services

```mermaid
flowchart LR
    J[Greenhouse, Lever] --> C[Collection]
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
| Reading | Keeps its own list of the ads to read, has Claude read them, respects the limits | reading, analysis_day, reading_block, reading_block_posting, and the ones of the quality check |
| Site | Shows the ads with the filters, and keeps accounts and marked jobs | its own copy of company and job_posting, analysis, reading_status, account, saved_job |

In the code each one is a module of Maven (`collection`, `reading`, `site`), and `common` has what they share, first of all the messages.
No module can use the code of another one: they know only `common`.

## Decisions

Goal of all of them: get hired by a product company, spending little. Between two valid solutions, the simplest one I can explain in an interview.

- **Three services, and the collection is on only when it is needed** (about 14 dollars a month more).
  Why: a clean split, at almost the price of two services. The collection works a few minutes a day.
  Accepted downside: one more thing that turns it on, and an alarm if it does not start.
  Rejected: three services always on (26 dollars, mostly for a collection that does nothing) and two services, with the site and the collection together
  (13 dollars, but a failure of the collection could still touch the site).
- **One database for each service, all on the same machine** (0 dollars).
  Why: every service has its own data, as in real microservices, without paying three machines.
  Accepted downside: the site keeps a copy of the ads, which can be some seconds late. If the machine stops, all three stop.
  Rejected: one shared database (the simplest, but a change in a table can break two services) and one machine for each (about 14 dollars more each).
- **Kafka on Confluent Cloud online, in Docker on my PC and in the tests** (0 dollars, then cents for the data).
  Why: somebody else keeps it running, it is in Stockholm like the app, and the messages stay after a restart.
  Accepted downside: one more account and one more key, with another company, and the price can change.
  Rejected: a container of ours on AWS (19.50 dollars, and it empties at every restart), a small server of ours (17 dollars, and the updates are my job)
  and MSK, the Kafka of AWS (71 dollars, and it needs the paid plan of AWS).
- **If the reading stops while Claude is answering, the ad is read again on its own**, as today.
  Why: the simplest, and no ad waits for me. Accepted downside: that one ad can be paid twice, about 2 cents each time.
  Rejected: putting it in "needs review" (never paid twice, but it waits for me) and sending the ads to Claude in groups (half the price, and the answers can be
  collected after a failure, but they can take up to 24 hours and the reading must be rewritten).
- **Online as soon as it is ready.** Why: it must be there before the post on LinkedIn.
  Accepted downside: the AWS credits end some days earlier. Rejected: only on my PC (I could not say "in production") and after the decision of February on AWS (later).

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
- **When it reads.** The reading looks at its list every hour, 10 minutes past. It does not know when a sync ends.
- **Kafka keeps the last message of every ad, forever** (a "compacted" topic). A service that starts from zero reads the topic from the beginning and has all the ads.
- **One partition for each topic.** All the messages stay in order, and the numbers are tiny. Accepted downside: only one copy of a service works on a topic at a time.

## If something stops

| What stops | What happens |
|---|---|
| The collection, halfway | The company in progress is undone and tried again. The ads not sent yet go at the next check |
| Kafka | The ads and the answers wait in the database, and an ERROR sends me an email. They go when it is back |
| The reading | The messages wait in Kafka. Its list and its limits are in the database, so it goes on from there |
| The site | The other two go on. The ads and the answers wait in Kafka |
| Kafka, while a service starts | It starts anyway: the site shows the ads it already has |
| The database | Everything that uses it stops, and the messages are tried again until it is back |
| A message that cannot be used | Tried 3 more times, then left out with an ERROR, so it does not block the ones after it |

## Online

Ready, **not launched**. Launching it costs about 14 dollars a month.

```mermaid
flowchart LR
    V[Visitor] -->|https| LB[Load balancer]
    LB --> S[Site, always on]
    LB -->|only my commands| R[Reading, always on]
    T[Clock, every hour] -->|turns on| C[Collection, some minutes]
    S <--> K[[Kafka on Confluent]]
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
- **One Confluent key for the three services**, which can use only names that start with `jobfinder.`. Why: one key to renew instead of three.
  Accepted downside: if it is stolen, all the messages can be read and written. They are public ads, and there is no user data in them.
- **The Confluent cluster cannot grow** (maximum 1 unit). Why: the first unit is free, each other one is about 100 dollars a month.
  Accepted downside: over 20 connections Confluent can refuse some, and the messages wait. The app as it is now uses 8 on my PC.

### The order on the day

Between 07:00 and 19:00, never while a block is being read. The site never stops, and nobody pays Claude.

| | Who | Step | How to go back |
|---|---|---|---|
| 0 | me | Some days before: the keys of the login ([how](../infra/README.md#login-with-google-and-github)). They are not on AWS yet, and step 5 stops without them | Delete them on Google and GitHub |
| 1 | me | Update `1-access.yaml` by hand in the AWS console, as the first time: the role of the clock and the new permissions | Nothing to do: they are only permissions |
| 2 | me | [The Confluent account](../infra/confluent.md), up to the key saved on AWS | Delete the cluster |
| 3 | Claude Code | `3-foundation.yaml` again (it keeps the images of three services), then `infra/create-databases.sh`, and a manual copy of the database | Nothing to do: the new databases are empty |
| 4 | Claude Code, after my yes | Merge and push. GitHub publishes the three images and puts the new site online, with the same ads as before. From here nobody downloads ads until step 8 | The previous version of the site: tried, it works on the changed tables |
| 5 | Claude Code | `infra/deploy-app.sh`: the site connects to Kafka, and loses the Claude key | The same as step 4 |
| 6 | Claude Code | `infra/deploy-services.sh`: the reading on, the collection ready with its clock off | Delete the stack `jobfinder-services` |
| 7 | Claude Code | `infra/move-data.sh`: ads and readings in the new databases, with the same numbers. The site is only read | Empty the two new databases and do it again |
| 8 | Claude Code | `infra/deploy-services.sh --on`: the collection starts, and sends everything to the other two once | `--off`: the site stays online with the ads it has |
| 9 | both | Checks: the same jobs on the site, the emails, a new ad after 19:00 | |

After step 8 the way back is no longer the old version: the new ads have no number of the job board in the site, so the old app would save them twice. If something is wrong the clock goes off,
the site stays online, and the problem is fixed. The copy of step 3 is the last resort.

### Checked, and not

- Checked on my PC on 28 December 2026, for free, with 1,610 real ads collected by the old app and made-up readings: the whole order above, without AWS.
  154 companies and 1,610 ads moved in 2 seconds. After everything was sent again, the ads, the facts, the marks of the users and the home page were identical; only one company had a newer date, because its
  sync was really tried again.
  Repeated after the last changes of the site, from the version that is online today, with 1,600 made-up ads: everything identical.
  A second run of the move is refused. The new site starts also with Kafka down, in 16 seconds. The old version starts again on the changed database.
- Checked before: the files with the official checker; the two databases on a real PostgreSQL (each user enters only its own); the test of the key on a Kafka that asks
  for a key and gives only those permissions; the services on a fake AWS.
- Not checked: the clock and the alarms (the fake AWS does not know them), the permissions on the real AWS, the scripts of steps 5-8 on the real AWS, and everything on
  the real Confluent, the number of connections included.

## After the launch

The site still has the tables and columns that belong to the other two now (reading_block, analysis_day, the ones of the quality check, external_id...). They are deleted some days later, with a migration
of its own: until then they are the way back.
