# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

**JobFinder reads developer job ads in Europe so you don't have to: it uses AI to pull out the years of experience, languages
and relocation rules buried in the text, and shows only the jobs that fit you, with the sentence that proves it.**

<sub>154 tech companies · checked twice a day · only countries where an EU citizen needs no visa</sub>

### [jobfinderfordevs.com](https://jobfinderfordevs.com) (beta)

[![The results page: a short card for each job, with the level, the languages, the work mode and the technologies](docs/images/results-page.png)](https://jobfinderfordevs.com)

## The problem

You open an ad: "Software Engineer", Warsaw or Krakow. It looks right. You read about the company, the team, the technologies, and
after 400 words you find the line that matters: *"C1 level in English and Polish"*. You don't speak Polish. Next ad.

That is [a real ad](https://jobfinderfordevs.com/postings/1075), and looking for a developer job in Europe means doing this hundreds
of times. "5+ years", fluent German, "you must already live here": what decides whether you can apply is only in the text, while job sites
filter mostly by title and city. An ad is about 860 words long, so 200 ads are 12 hours of reading, just to find the few you can apply to.

With JobFinder:

- **You filter on what the ad says, not only on its title.** Years, level, languages and relocation come from the full text.
- **You can check every answer.** Each job has a table: what you asked, what the ad says, and the sentence it comes from.
  The level is an estimate, and it is marked as one. If the ad says nothing, you read "Not stated".
- **You see only jobs you can really take.** No visa needed for an EU citizen, straight from the companies' job boards.
  Closed ads disappear.

## How it works

```mermaid
flowchart LR
    B[Company job boards<br>Greenhouse, Lever] -->|twice a day| C[Collection]
    C -->|developer jobs,<br>allowed countries| K[[Kafka]]
    K -->|new or changed ads| R[Reading]
    R <-->|text / facts| A[Claude]
    R -->|checked facts| K
    K -->|ads and facts| S[Site<br>filters in plain Java, no AI]
    V[Visitor] --> S
```

Three services, each with its own PostgreSQL database. They talk only through Kafka.

1. **Collection.** It downloads the open jobs, adds the new ones, updates the changed ones and closes the ones that disappeared.
   Jobs that are clearly not for developers, or clearly in a country that needs a visa, are dropped before they cost anything.
2. **Reading.** Claude reads each ad once and returns facts: years, level, languages, place, relocation, work mode, technologies.
3. **Filters.** Plain Java compares the facts with what you asked. You decide what happens when the ad does not say something:
   hide the job or show it.
4. **Page.** A short card for each job, and a table that explains why it matches.

## Engineering decisions

**The AI extracts facts, plain Java decides.**
An ad is read and paid for once. After that, every filter is ordinary code: fast, free and covered by tests.
*Trade-off:* to extract a new fact, every open ad must be read and paid for again.

**Every quoted sentence is checked against the ad.**
The app searches each quote in the text. If the AI made one up, the whole answer is rejected and the ad is read again, at most 3 times:
an invented requirement would hide a good job, and nobody would notice.
*Trade-off:* one bad quote means paying for the whole reading again. And the check proves that the sentence exists, not that the AI
understood it.

**The spending limit lives in the database.**
At most 50 paid readings a day, even after a restart or with more copies of the app. So a bug costs about one dollar a day, not a surprise bill.
*Trade-off:* when many new ads arrive together, some wait for the next day.

**Three services with Kafka, because they fail for different reasons.**
If Claude or a job board is down, the site does not notice. Each service keeps in its database what it still has to send, and marks it as sent
only when Kafka has it (outbox pattern), so with Kafka down no ad is lost. Messages can arrive twice or in any order: the result is the same.
*Trade-off:* about 10 useful ads a day do not need Kafka. It costs about 14 dollars a month more, the site shows a copy that can be some
seconds late, and there are three things to watch instead of one.

**One lock in PostgreSQL for all the copies of a service.**
Two copies can be on at the same moment, but only one sync may run at a time. If a copy dies halfway, its connection closes and the lock frees
itself. A "sync running" flag in a table would stay on until somebody noticed.
*Trade-off:* the lock keeps one database connection busy for the whole sync.

**Infrastructure as code, updates without downtime.**
The AWS setup is written in CloudFormation. Every push with green tests goes online on its own: the new version starts next to the old
one, which stops only when the new one is ready. In a real update, with one request a second, the site answered 199 times out of 199.
*Trade-off:* it costs about three times as much as a single server.

The full reasoning, with the options I rejected: [scope and hosting](docs/03-v1-scope.md), [data model and rules](docs/04-domain-model.md),
[tech choices](docs/05-tech-stack.md), [services and Kafka](docs/07-services.md), [AWS setup](infra/README.md).

## Stack

| | |
|---|---|
| Backend | Java 25, Spring Boot 4 (Web MVC, Data JPA, Security, Actuator), Thymeleaf |
| Messages | Kafka (Confluent Cloud) |
| Database | PostgreSQL, one for each service, Flyway |
| AI | Claude API |
| Tests | JUnit, Mockito, Testcontainers (integration tests on a real PostgreSQL and a real Kafka) |
| Infrastructure | Docker, GitHub Actions, AWS (ECS Fargate, RDS, load balancer, EventBridge Scheduler, CloudFormation) |
| Structure | Three services in one Maven repository, with packages by feature |

## Status

JobFinder is online in **beta**.

**Working today**
- The jobs of 154 companies are updated every day at 07:00 and 19:00 (Berlin time)
- Filters on place, years and relocation, and what to do when the ad does not say it, on the levels you want and on the languages you speak
- A page for each job that shows how it matches your filters, and why
- One card for the same job in many places, with the link for each place

**Checked**
- 50 ads read by the AI, all without a mistake (goal: 9 out of 10). I judged 13 of them, a second AI judged 37 without seeing the answers,
  and I decided the doubtful cases ([how, and what it does not prove](docs/03-v1-scope.md#quality-check-the-rules-28-december-2026))

**Coming next**
- Automatic reading of the new ads, turned on when the old ones are read and checked. Until then I start the readings by hand, so not every new job is on the site yet
- Login with Google or GitHub, to keep track of the applications and hide jobs (built, not turned on yet)
- A list of the jobs that need a review

The whole plan is in the [roadmap](docs/06-roadmap.md).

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
