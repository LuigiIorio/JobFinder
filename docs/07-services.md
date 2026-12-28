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
| Collection | Downloads the ads, drops the ones that are not for us, notices what is new, changed or closed | company, job_posting |
| Reading | Keeps its own list of the ads to read, has Claude read them, respects the limits | reading, analysis_day, reading_block, reading_block_posting, and the ones of the quality check |
| Site | Shows the ads with the filters | analysis, and later its own copy of the ads |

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

- **What travels.** Two topics: `jobfinder.postings` (an ad as it is now, with its text, open or closed) and `jobfinder.readings` (what Claude found in it).
  A message is a picture of the whole thing, not "what changed": whoever gets it needs nothing else, and getting it twice does no harm.
- **No ad is lost.** The collection writes down, next to each ad, the last version it sent. After every sync it sends the ads whose version is different, and writes
  it down only when Kafka says "I have it". If Kafka is down the ad stays different, and it goes at the next hourly check. The reading does the same with its answers.
  This is called the outbox pattern; here the outbox is a column, not one more table.
- **No ad is paid twice.** The reading has one row for each ad, with the version of the text. A message with a version it already has changes nothing.
  The only gap is the one decided above: Claude has answered, and the answer is not saved yet.
- **Why the reading has a list and does not read straight from Kafka.** Kafka gives the messages in order of arrival. Our rules want the newest first, 50 a day, and the blocks.
  So Kafka delivers, and the list decides.
- **An ad that changes while Claude reads it.** The answer is saved for the old text, and the new text waits its turn. So the collection and the reading do not wait for each other any more.
- **When it reads.** The reading looks at its list every hour, 10 minutes past. It does not know when a sync ends.
- **Kafka keeps the last message of every ad, forever** (a "compacted" topic). A service that starts from zero reads the topic from the beginning and has all the ads.
- **One partition for each topic.** All the messages stay in order, and the numbers are tiny. Accepted downside: only one copy of a service works on a topic at a time.

## The switch

`jobfinder.kafka.enabled`, off by default and online. Off: the same messages go straight from one part of the app to the other, without Kafka. On: they go through Kafka.
The rest of the code is the same, so going back is one setting. When the switch moves, everything is sent again once, on its own: in the trial one message was
still inside Kafka when it was switched off, and that ad was missing. It costs nothing, because what was already read stays read.

## If something stops

| What stops | What happens |
|---|---|
| The collection, halfway | The company in progress is undone and tried again. The ads not sent yet go at the next check |
| Kafka | The ads and the answers wait in the database, and an ERROR sends me an email. They go when it is back |
| The reading | The messages wait in Kafka. Its list and its limits are in the database, so it goes on from there |
| The site | The other two go on. The answers wait in Kafka |
| The database | Everything that uses it stops, and the messages are tried again until it is back |
| A message that cannot be used | Tried 3 more times, then left out with an ERROR, so it does not block the ones after it |

## Online

Ready in `infra/`, **not launched**. Launching it costs about 14 dollars a month.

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

- **The collection starts every hour**, not only at 07:00 and 19:00. Why: today too the app checks every hour, so a company that failed, or an ad that could not be sent,
  is tried again soon. When there is nothing to do it turns itself off at once.
- **An alarm if the collection has not finished for 3 hours.** Why: a service that is off most of the time can stay off without anybody noticing.
  Its last log line, `Collection finished`, is what the alarm counts.
- **An alarm if the reading does not answer for 10 minutes.** An ERROR of any of the three sends the same email as today.
- **When the reading is updated, the old copy stops before the new one starts.** Why: never two copies that read the same ad. The messages wait in Kafka for a minute.
- **The addresses of my commands do not change:** the load balancer sends `/analysis` and `/analyses` to the reading.
- **One Confluent key for the three services**, which can use only names that start with `jobfinder.`. Why: one key to renew instead of three.
  Accepted downside: if it is stolen, all the messages can be read and written. They are public ads, and there is no user data in them.
- **The Confluent cluster cannot grow** (maximum 1 unit). Why: the first unit is free, each other one is about 100 dollars a month.
  Accepted downside: over 20 connections Confluent can refuse some, and the messages wait. The app as it is now uses 8 on my PC.

### The order on the day

1. (me) Update `1-access.yaml` by hand in the AWS console, as the first time: the role of the clock and the new permissions.
2. (me) [The Confluent account](../infra/confluent.md), up to the key saved on AWS.
3. `3-foundation.yaml` again (it keeps more versions, because now they are of three services), then `infra/create-databases.sh`.
4. The site goes through Kafka: `infra/deploy-app.sh`.
5. The reading and the collection: push, so GitHub publishes them, then `infra/deploy-services.sh`. Never while a block is being read.

### Checked, and not

- Checked on my PC, for free: the files with the official checker; the two databases on a real PostgreSQL (each user enters only its own);
  the test of the key and the app itself on a Kafka that asks for a key and gives only those permissions;
  the script of the keys with made-up keys; the services on a fake AWS.
- Not checked: the clock and the alarms (the fake AWS does not know them), the permissions on the real AWS, and everything on the real Confluent, the number of connections included.

### Still missing, after the login is in main

- The three modules, the site's copy of the ads, the separate databases in the code, and moving the data already there.
- The collection that does its work, writes `Collection finished` and turns itself off.
- GitHub that publishes three images (`reading-<commit>`, `collection-<commit>`) and updates the reading.
- `deploy-app.sh` must check that the Confluent key is there, and the site must lose the Claude key.

## The steps

1. **Every part touches only its tables.** Collection and reading: done. The site still reads the ads from the tables of the collection: it gets its own copy after the login is in main,
   because the two works touch the same files.
2. **Kafka on my PC and in the tests.** Done for the ads and for the answers.
3. Permissions on AWS and the Confluent account. **The files and [the guide](../infra/confluent.md) are ready**, nothing is launched. From the launch it costs money.
4. The reading becomes a service of its own, next to the app. Never while a block is being read.
5. The same for the collection.
6. The old code and the old columns go away.
