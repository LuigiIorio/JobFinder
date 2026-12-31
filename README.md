<img src="site/src/main/resources/static/favicon.svg" alt="" width="64" height="64">

# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

### Find a developer job in Europe, without spending hours reading hundreds of ads yourself.

On most job sites, you have to open every ad and read it to the end to find out if you can apply. JobFinder does it for you: AI reads the whole ad and shows you the seniority they want, the languages you need, and whether you must already live in the country. So you only open the jobs that really fit you.

**Live at [jobfinderfordevs.com](https://jobfinderfordevs.com)**, no sign-up needed.

<a href="https://jobfinderfordevs.com">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/home-dark.png">
    <img alt="The JobFinder home page with four filters chosen: Germany, Junior, Mid and English. On the left, the junior and mid jobs that match. On the right, a mid-level job in Berlin with its summary: level, years, programming language, languages and work mode" src="docs/images/home-light.png">
  </picture>
</a>

## Why I built it

Anyone who has looked for a developer job in Europe knows how much time goes on reading ads for jobs you can't apply for.

Job sites let you filter by title and city, but what decides whether you can apply is buried in the text: the seniority, the years of experience, the languages you need, whether the job is remote, whether you must already live in the country. You read hundreds of ads to find a few that fit, so I built something that reads them for you.

## What it does

| The problem | What JobFinder does |
|---|---|
| There are many job boards, and each one shows different jobs. To see them all, you have to check them all. | The jobs come straight from the careers pages of 2,000+ companies, in one list. Twice a day, new ones are added and closed ones are removed. |
| On many job sites, search and filters only sort the results, they don't really filter them. You search for "Java developer" and get a job where the only required language is PHP. You ask for junior and get senior. | An LLM reads the whole ad, so the filters really filter: choose junior and English, and you see only the jobs that match. You can filter by level, languages, work mode, relocation and location, and every job shows the programming language it requires, if the ad states one. |
| The detail that rules you out is at the very end of the ad: you need C1 Polish, or you must already live in the country. | You see it before you open the ad. Each field shows the sentence it came from, or is marked as an AI estimate. If the ad doesn't say, you see "Not stated". |

It lists only jobs in countries where EU citizens need no visa.

Here is a real ad. The title says "Software Engineer" and the location says Warsaw. Only the long description tells you that the role is senior, requires C1 Polish and is a freelance contract. On JobFinder you see all of that before you click:

<a href="https://jobfinderfordevs.com/postings/1075">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/ad-dark.png">
    <img alt="The summary of the RTB House ad: level Senior, languages English and Polish, work mode Remote, contract Freelance, each with the sentence in the ad it comes from, or marked as an AI estimate" src="docs/images/ad-light.png">
  </picture>
</a>

## Results

- **AI costs cut from an estimated $2,500 to $30.** A custom algorithm finds the developer jobs in Europe, so the AI reads only the 3% of ads that matter.
- **100,000+ ads scanned in 7 minutes**, twice a day.
- **Filters that show the right jobs.** 5,500+ filter combinations were tried on the live site and compared with a separate program. Every one returned the right jobs.
- **Zero downtime.** During eight releases the live site received 4,000+ requests and answered all of them.
- **A home page 10x faster**, from 3.9 to 0.4 seconds.
- **Shipped fast.** The first version was live on AWS about 30 hours after the first commit. The next day I split it into three services with Kafka, and the site stayed online the whole time.

## How it works

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/architecture-dark.png">
  <img alt="Collection downloads the ads from the job boards and sends them to Kafka. Reading picks them up, has the Claude API extract the facts and sends the facts back to Kafka. Site receives ads and facts and shows them to developers. Each service has its own PostgreSQL database. Everything runs on AWS." src="docs/images/architecture-light.png">
</picture>

There are three Spring Boot microservices, each with its own PostgreSQL database. They never call each other directly: they pass messages through Kafka.

- **Collection** runs twice a day. It downloads all the open ads, keeps only the developer jobs in Europe, and finds which ones are new, changed or closed. After a few minutes it shuts down.
- **Reading** sends each new ad to an LLM (Claude, through its API), checks the answer and saves the facts: level, languages, work mode and so on.
- **Site** receives the ads and the facts, keeps its own copy and shows them to visitors. It is the only service that knows about users.

I split it this way so that one failure doesn't stop everything. If a job board, Claude or Kafka goes down, the site stays up with the jobs it already has. If a service is down or being updated, its messages wait in Kafka, and when it comes back it continues from where it stopped, so nothing is lost. If I add a new service, it can read every ad from the start.

## Decisions and trade-offs

**Model choice.** I tested three Claude models on the same ads, then ran 30 developer ads through the best two. The cheaper of those two cost a third less, but its mistakes were the kind that add requirements the ad never stated, like a language nobody asked for. That kind of mistake hides a good job and nothing tells you. So I chose the safer one.

**What the AI is allowed to do.** The AI only extracts facts. For each fact the ad states, it must give the sentence that proves it, and my code checks that the sentence is really in the ad. If a filter depends on a sentence that isn't there, the answer is thrown away and the ad is read again, up to three times in all. What the AI estimates, like the level, is marked as an estimate on the site. The filters themselves are plain Java with tests: no AI involved.

**Kafka.** I run Kafka on a small server of my own, so I made sure that losing it would lose no data. Collection and Reading save everything in their own database first, and mark a message as sent only when Kafka confirms it (the outbox pattern). If Kafka comes back empty, they send everything again. I tested it on a local copy of the production server: I deleted the server and its disk, and the databases ended up identical.

## How I test it

**The code.** 700+ automated tests run on every push, including integration tests against a real PostgreSQL and a real Kafka, and tests that click through the site in a real browser. If one fails, nothing goes online.

**The AI.** I test the instructions before paying for them. One group of agents reads 100 real ads with the same instructions as the app, and another group reads them without seeing the answers. Where they disagree, the ad is read again, and I fix the cause of the mistake, not the single ad. Every round uses new ads. In 3 rounds, the ads with a mistake went from 7 to 4 out of 100.

**The site under pressure.** On a local copy, 30 made-up visitors clicked at random more than 10,000 times. I also tried up to 200 users together and stopped the database while the site was in use. What broke was fixed.

## How I built it

I built JobFinder by directing a team of AI agents.

I decided what to build and how: the product, the data model, the architecture, and what happens when something fails. I write every decision down before the code. Several Claude Code agents work in parallel and write most of the code from those decisions. I supervise their work, and nothing goes online until I approve it.

<details>
<summary>Tech stack</summary>

| | |
|---|---|
| Backend | Java 25, Spring Boot 4 (Web MVC, Data JPA, Security, Actuator), Thymeleaf |
| Messaging | Kafka with Spring for Apache Kafka: three compacted topics, one partition each |
| Database | PostgreSQL, one database per service, Flyway migrations |
| LLM | Claude API, batch requests |
| Login | OAuth2 with Google and GitHub, sessions in PostgreSQL |
| Testing | JUnit, Mockito, Testcontainers |
| Cloud | AWS: ECS Fargate, EC2, RDS, Application Load Balancer, EventBridge Scheduler, all defined in CloudFormation |
| Containers | Docker, and Kubernetes: the whole system also runs on a local cluster, with plain manifests in `k8s/` and a GitHub Actions workflow that checks the site keeps responding during a rolling update |
| CI/CD | GitHub Actions: tests, CodeQL, Dependabot, automatic deployment |
| Security | Content Security Policy, per-client rate limiting, back-off after failed logins |

</details>

<details>
<summary>When something fails</summary>

| What fails | What happens |
|---|---|
| A job board | That company is retried later. The rest of the sync carries on |
| Claude | The ads wait in Reading's queue. The site keeps showing what it has |
| Kafka | Ads and facts wait in the databases and go out when it's back, within an hour |
| Kafka, lost for good | One command creates a new broker, and Collection and Reading resend everything on their own |
| Reading or Site | The messages wait in Kafka and the service picks up where it left off |
| PostgreSQL | Everything that needs it stops. The three databases share one server to keep the cost down |

Every message carries the full current state of an ad, so a duplicate changes nothing, and facts that arrive before their ad are parked until it shows up. One partition keeps each topic in order.

One small broker and one partition per topic are enough for these volumes. They also mean that new ads are delayed while the broker is down, and that only one instance of a service consumes a topic at a time.

Other trade-offs: the whole setup costs about $85 a month. A developer job with an unusual title never reaches the model, and a new kind of fact means paying to read every open ad again. New ads are capped at 150 a day by a counter in PostgreSQL, so the cap survives a restart, and AWS emails me if the costs go over what I expect.

</details>

<details>
<summary>Run it locally</summary>

You need Java 25 and Docker. Start each service in its own terminal, Site first, because it also starts PostgreSQL and Kafka.

```
./mvnw -pl site -am spring-boot:run
./mvnw -pl collection -am spring-boot:run
./mvnw -pl reading -am spring-boot:run
```

Then open http://localhost:8080.

- Collection downloads the ads, sends them to Kafka and shuts down. The next run looks for new ones only after 07:00 or 19:00 (Berlin). To do it right away, add `-Dspring-boot.run.arguments=--jobfinder.sync.everything=true`.
- The site shows only ads that Claude has read, so it starts empty. Set `ANTHROPIC_API_KEY` before starting Reading, then send the first request in `http/analysis.http`. This costs real money: about 2 cents per ad.
- Admin pages on your machine: user `admin`, password `local`.
- Tests: `./mvnw -T 1C verify`, with Docker running.

</details>

## Documentation

- [Scope](docs/03-v1-scope.md): what the app does and what I left out
- [Data model](docs/04-domain-model.md): how ads, facts and users are stored
- [Tech choices](docs/05-tech-stack.md): what I use and what I rejected
- [Services and Kafka](docs/07-services.md): how the three services work together, and Kubernetes
- [AWS](infra/README.md): how it runs online
- [Measurements](docs/08-measurements.md): how I got the numbers on this page
- [Roadmap](docs/06-roadmap.md): what comes next

## Contact

If you want to know more about me or the project, find me on [LinkedIn](https://www.linkedin.com/in/luigiiorio) or [write to me](https://jobfinderfordevs.com/contact).
