# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

## Spend your time applying, not scrolling.

**JobFinder reads developer job ads all over Europe and shows you only the ones that fit you.**

**2,000+** companies · **100,000+** job ads scanned twice a day · **3** sources: Greenhouse, Lever and Ashby

### Live at [jobfinderfordevs.com](https://jobfinderfordevs.com)

[![The home page: the filters, the list of the jobs on the left, and the open ad on the right with its facts](docs/images/home.png)](https://jobfinderfordevs.com)

## The problem

I looked for a developer job in Europe, and I met the same three problems every day. So I built JobFinder.

| The problem | How JobFinder solves it |
|---|---|
| **Too many sites.** Every company has its own job page, and nobody can visit them all. | **One place.** The jobs come straight from the companies' own pages. New ones are added and closed ones disappear, twice a day. |
| **Filters that don't work.** You ask for junior, and you get senior. | **Filters that work.** AI reads the whole ad, not just the title. You filter on what the ad really asks for: level, languages, work mode, relocation. |
| **Ads that are not clear.** What decides if you can apply is hidden in the text, or it is not there at all. | **No surprises.** Every ad becomes the same short table, and under each answer there is the sentence it comes from, or the reason if the AI estimated it. If the ad doesn't say something, you read "Not stated". |

And only in countries where an EU citizen needs no visa.

### A real ad, in five seconds

The title says only "Software Engineer". The text is long, and what matters is spread all over it: the job is for a senior,
you must speak Polish, and the contract is freelance. JobFinder puts it all in one table ([see it live](https://jobfinderfordevs.com/postings/1075)):

[![The table of an ad: level, years, languages, work mode and contract, each one with the sentence it comes from](docs/images/ad.png)](https://jobfinderfordevs.com/postings/1075)

### Java in the title does not mean you need Java

[Java Software Engineer](https://job-boards.greenhouse.io/purestorage/jobs/8378714) at Pure Storage (now Everpure), in Prague. You write Go, so you skip it. But the text asks for
*"a modern backend programming language (Java is preferred, Python/Go nice to have)"*. Java is a preference, not a requirement: **you can apply.**

That is why the programming language is one of the facts. JobFinder shows only the languages you **must** know, with the years if the ad asks for them,
and never the ones that are just nice to have. It is there to inform you: no job is hidden because of it.

## Architecture

```mermaid
flowchart LR
    B[Company job boards<br>Greenhouse, Lever, Ashby] -->|twice a day| C[<b>Collection</b><br>finds the ads]
    C -->|ads| K[[<b>Kafka</b>]]
    K -->|ads| R[<b>Reading</b><br>finds the facts]
    R <-->|text / facts| A[Claude]
    R -->|facts| K
    K -->|ads and facts| S[<b>Site</b><br>filters and shows]
    S <--> V[Visitor]
    C --- D1[(PostgreSQL)]
    R --- D2[(PostgreSQL)]
    S --- D3[(PostgreSQL)]
```

Three Spring Boot services, each with its own database. They never call each other: they talk only through Kafka.

- **Collection** downloads the open jobs, drops the ones that are clearly not for us, and notices what is new, changed or closed.
  It works for a few minutes, then turns itself off.
- **Reading** keeps the list of the ads to read. Claude reads each one and returns the facts.
- **Site** keeps its own copy of ads and facts, and compares them with your filters. It is the only one that knows the visitors.

**Why three services?** They fail for different reasons, and visitors should not notice. If a job board, Claude or Kafka is down,
the site still shows the jobs it has. It started as one app.
*Trade-off:* the site can be some seconds behind, and there are three things to watch instead of one.

**Why Kafka?** A service can be updated, stopped and restarted without touching the others: its messages wait for it,
and it goes on from where it was. And a new service can read all the ads again from the beginning.
*Trade-off:* one more system to run. Online it is one small server: if it stops, the new ads wait.

**What if Kafka is down?** No ad is lost. Each service saves first in its own database, and marks a message as sent only when Kafka has it
(outbox pattern). What is left goes at the next check, within an hour.
If the Kafka server is lost with its disk, the services notice that the new one is empty, and send everything again.

**What if a message arrives twice, or in the wrong order?** Nothing changes. A message is a full picture of the ad, not "what changed",
and the site reaches the same result in any order. An ad whose facts are saved is not paid for again.

**Why a database for each service?** Changing a table can break only the service that owns it. To spend less, the three databases are on the same machine.
*Trade-off:* if that machine stops, all three stop.

## Engineering decisions

**Cheap filters first, AI last.**
Reading all the ads once with AI would cost about 2,500 dollars. Plain code first drops what is clearly not for us, so it costs about 70.
One round, on 28 December 2026 (rounded numbers):

| Step | Ads left |
|---|---|
| Downloaded from 2,000+ companies | 108,000 |
| In a country where an EU citizen needs no visa | 35,000 |
| With a developer title: only these are read by the AI | 3,000 |

*Trade-off:* a developer job with an unusual title can be lost.

**The AI extracts facts, plain Java decides.**
Every filter is ordinary code: fast, free and covered by tests. One rule for all: if you choose something, you see only the jobs that say it.
The page tells you how many others don't say it, and one click adds them.
*Trade-off:* to extract a new fact, every open ad must be read and paid for again.

**Every quoted sentence is checked against the ad.**
The app searches each quote in the text. If the AI made up one that a filter uses, the whole answer is rejected and the ad is read again, at most 3 times:
an invented requirement would hide a good job, and nobody would notice.
*Trade-off:* the check proves that the sentence exists, not that the AI understood it. For that there is a [quality check](docs/03-v1-scope.md#quality-check-the-rules-28-december-2026): 50 ads, no mistakes found.
I judged 13 of them, a second AI judged 37 without seeing the answers, and I decided the doubtful cases.

**The same job is one card.**
Companies publish one ad for each city, and sometimes on two job boards. JobFinder puts them together, and you choose the place.
*Trade-off:* the title alone is not enough to know that two ads are the same job, so half of the technologies must match too.

**The spending limit lives in the database.**
At most 50 paid readings a day, even after a restart or with more copies of the app. The old ads are read in blocks, each with its own maximum in dollars.
So a bug cannot become a surprise bill.
*Trade-off:* when many new ads arrive together, some wait for the next day.

**Gentle with the job boards.**
At most 4 requests a second for each one, and 1 where they ask for it. A whole round still takes about 8 minutes.
*Trade-off:* it could be faster, but Greenhouse blocked us when we tried.

**One lock in PostgreSQL for all the copies of a service.**
Only one collection may run at a time. If a copy dies halfway, its connection closes and the lock frees itself. A "running" flag in a table would stay on
until somebody noticed.
*Trade-off:* the lock keeps one database connection busy the whole time.

**Infrastructure as code, updates without downtime.**
The AWS setup is written in CloudFormation, and every push with green tests goes online on its own. The new version of the site starts next to the old one,
opens its own pages to warm up, and only then gets the visitors. In two real updates, with one request a second, the site answered 1,076 times out of 1,076.
*Trade-off:* everything together costs about 84 dollars a month, about four times as much as a single server.

The full reasoning, with the options I rejected and their prices: [scope, companies and hosting](docs/03-v1-scope.md), [data model and rules](docs/04-domain-model.md),
[tech choices](docs/05-tech-stack.md), [services and Kafka](docs/07-services.md), [AWS setup](infra/README.md).

## Stack

| | |
|---|---|
| Backend | Java 25, Spring Boot 4 (Web MVC, Data JPA, Security, Actuator), Thymeleaf |
| Messages | Kafka |
| Database | PostgreSQL, Flyway |
| AI | Claude API |
| Tests | 300+ automated tests: JUnit, Mockito, Testcontainers (on a real PostgreSQL and a real Kafka) |
| Infrastructure | Docker, GitHub Actions, AWS (ECS Fargate, EC2, RDS, load balancer, EventBridge Scheduler, CloudFormation) |
| Structure | Three services in one Maven repository, with packages by feature |

There is also a public [REST API](https://jobfinderfordevs.com/swagger-ui.html).

## Status

JobFinder has been in production since 27 December 2026. It is still called **beta** for one reason: the AI has not read all the ads yet.
The site shows only the ones it has read. I start the readings in blocks, and each block is checked before the next one starts. Then the new ads will be read on their own.

What comes next is in the [roadmap](docs/06-roadmap.md).

## Built with an AI agent

I made the product and architecture decisions: what the app does, the data model, what happens when something fails, which trade-offs to accept.
They are in [docs](docs), each with its reasons. [Claude Code](https://claude.com/claude-code) wrote most of the code from those decisions, in small steps,
with automated tests on every push.

Made by Luigi Iorio, Java backend developer. [Get in touch](https://jobfinderfordevs.com/contact)

<details>
<summary><b>Run it on your computer</b></summary>

You need Java 25, and Docker running: the first service starts PostgreSQL and Kafka. One terminal for each service:

```
./mvnw -pl site -am spring-boot:run
./mvnw -pl collection -am spring-boot:run
./mvnw -pl reading -am spring-boot:run
```

Then open http://localhost:8080.

- **Jobs:** the collection downloads them from the job boards, sends them and turns itself off. Start it again to look for new ones.
- **Reading the ads:** the page shows only the ads already read by Claude, so at first it is empty. Set the environment variable
  `ANTHROPIC_API_KEY` before starting the reading, then send the first request in [http/analysis.http](http/analysis.http).
  **It spends real money:** about 2 cents an ad, and the answer says the total.
- **Password:** commands and service pages ask for one. On your computer it is user `admin`, password `local`.
- **Tests:** `./mvnw -T 1C verify`, with Docker running.
- **A database from before the three services:** once, run `docker exec -i jobfinder-postgres-1 psql -U jobfinder < infra/local-databases.sql`,
  start the reading, start the collection with `-Dspring-boot.run.arguments=--jobfinder.sync.automatic=false`, then run `infra/move-data.sh --local`.

</details>
