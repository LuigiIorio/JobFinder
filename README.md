<img src="site/src/main/resources/static/favicon.svg" alt="" width="64" height="64">

# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

**An AI-powered job site for developers in Europe. It reads every ad in full, so you can filter by what the job actually asks for, not just by its title.**

Live at **[jobfinderfordevs.com](https://jobfinderfordevs.com)**, no sign-up needed.

Designed, built and run by Luigi Iorio, backend developer · [LinkedIn](https://www.linkedin.com/in/luigiiorio) · [Contact](https://jobfinderfordevs.com/contact)

Java 25 · Spring Boot 4 · Kafka · PostgreSQL · AWS · Docker · Kubernetes · Claude API

**2,000+** companies checked twice a day · **100,000+** ads scanned in **7 minutes** · AI bill: **$30** instead of an estimated $2,500

<a href="https://jobfinderfordevs.com">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/home-dark.png">
    <img alt="The JobFinder home page with four filters chosen: Germany, Junior, Mid and English. On the left, the junior and mid jobs that match. On the right, a mid-level job in Berlin with its summary: level, years, programming language, languages and work mode" src="docs/images/home-light.png">
  </picture>
</a>

## Why I built it

Anyone who has looked for a developer job in Europe knows how much time goes on reading ads for jobs you can't apply for.

Job sites have filters for level and remote work, but they often don't match what the ad asks for. What decides whether you can apply is buried in the text: the seniority, the years of experience, the languages you need, whether the job is remote, whether you must already live in the country. You read hundreds of ads to find a few that fit, so I built something that reads them for you.

## What it does

| The problem | What JobFinder does |
|---|---|
| Every company has its own careers page, and nobody can check them all. | The jobs come straight from the careers pages of 2,000+ companies, in one list. Twice a day, new ones are added and closed ones are removed. |
| Filters on most job sites don't match what the ad asks for. You ask for junior and get senior. | Claude reads the whole ad, so you can filter by level, languages, work mode, relocation and location, as the ad states them. |
| The detail that rules you out is in the sixth paragraph, or missing. | Every ad gets the same short summary, and each field shows the sentence it came from, or is marked as an AI estimate. If the ad doesn't say, you see "Not stated". |

It lists only jobs in countries where EU citizens need no visa.

Here is a real ad. The title says "Software Engineer" and the location says Warsaw. Only the long description tells you that the role is senior, requires C1 Polish and is a freelance contract. On JobFinder you see all of that before you click ([open this ad on the site](https://jobfinderfordevs.com/postings/1075)):

<a href="https://jobfinderfordevs.com/postings/1075">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/ad-dark.png">
    <img alt="The summary of the RTB House ad: level Senior, languages English and Polish, work mode Remote, contract Freelance, each with the sentence in the ad it comes from, or marked as an AI estimate" src="docs/images/ad-light.png">
  </picture>
</a>

## Results

- **Reading every ad would have cost about $2,500. I spent $30.** Plain code throws out everything that isn't a developer job in Europe, and only the 3% left goes to Claude, in batches at half price.
- **100,000+ ads scanned in 7 minutes**, twice a day, straight from the careers pages of 2,000+ companies.
- **Filters you can trust.** I had 5,500+ searches on the live site checked against a separate implementation. Every one returned the right jobs.
- **Releases nobody notices.** The site answered all 4,000+ requests sent to it during eight production deployments.
- **A home page 10x faster**, from about 4 seconds to 0.4 with 2,000 jobs on a machine as small as the one in production.
- **In production about 30 hours after the first commit.** The split into three services with Kafka came the next day, with the site up the whole time.

## How it works

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/architecture-dark.png">
  <img alt="Collection downloads the ads from the job boards and sends them to Kafka. Reading picks them up, has the Claude API extract the facts and sends the facts back to Kafka. Site receives ads and facts and shows them to developers. Each service has its own PostgreSQL database. Everything runs on AWS." src="docs/images/architecture-light.png">
</picture>

There are three Spring Boot services, each with its own PostgreSQL database. They never call each other and talk only through Kafka.

- [Collection](collection) downloads the open ads, keeps the developer jobs in Europe and works out what is new, changed or closed. It runs for a few minutes and exits.
- [Reading](reading) queues the ads, sends them to Claude, checks the answers and stores the facts.
- [Site](site) keeps its own copy of ads and facts, serves the pages and is the only one that knows about users.

I split it this way so that a failure stays where it happens. If a job board, Claude or Kafka is down, visitors can still browse the jobs already there. Kafka sits between them, so a service can be down or redeploying and no work is lost: its messages wait, and it picks up where it left off. A new service can also replay every ad from the start. The price is one more system to run.

## Decisions and trade-offs

**Model choice.** I ran the same ads through three Claude models, then ran 30 developer ads through the best two. The cheaper of those two cost a third less, but its mistakes were the kind that add requirements the ad never stated, like a language nobody asked for. That kind of mistake hides a good job and nothing tells you. So I pay less than a dollar a day more for the safer one.

**What the model is allowed to do.** Claude only extracts facts. Each fact the ad states comes with the sentence it was taken from, and the app checks that the sentence really is in the ad. If a sentence that a filter depends on isn't there, the answer is rejected and the ad is read again, up to three times in all. Estimates, like the level, are labelled as estimates. I also keep checking the answers. In the last check, more than 90 ads out of 100 had no clear mistake in any fact, and level, years and contract had none at all. Matching jobs against your filters is ordinary Java with tests.

**Kafka.** I wanted a managed Kafka, but Confluent Cloud wasn't accepting new sign-ups that day, so the broker runs on a small EC2 server of my own. Since it was now my problem when it broke, I made sure losing it would do no damage. Collection and Reading each save to their own database first and mark a row as sent only after Kafka acknowledges it (the outbox pattern, with two columns instead of a separate table). If a new, empty broker answers, they send everything again. I tested that on a local replica of the production broker by deleting the server and its disk, and the databases ended up identical.

The rest, with the options I rejected: [scope](docs/03-v1-scope.md), [data model](docs/04-domain-model.md), [tech choices](docs/05-tech-stack.md), [services and Kafka](docs/07-services.md), [AWS](infra/README.md).

## How I built it

The product and architecture decisions are mine: what the app does, the data model, how the services talk, what happens when something fails and which trade-offs to accept. I write each choice down in [docs](docs) before the code. [Claude Code](https://claude.com/claude-code) wrote most of the code from those decisions, in small steps. 700+ automated tests run on every push, including integration tests against a real PostgreSQL and a real Kafka, and a failing test blocks the deployment.

It's in beta, and every page has a Feedback link. What comes next is in the [roadmap](docs/06-roadmap.md).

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
| Cloud | AWS: ECS Fargate, EC2, RDS, Application Load Balancer, EventBridge Scheduler, all defined in [CloudFormation](infra) |
| Containers | Docker, and [Kubernetes](docs/07-services.md#on-kubernetes): the whole system also runs on a local cluster, with plain manifests in [`k8s/`](k8s) and a GitHub Actions workflow that checks the site keeps responding during a rolling update |
| CI/CD | GitHub Actions: tests, CodeQL, Dependabot, automatic deployment |
| Security | Content Security Policy, per-client rate limiting, back-off after failed logins ([details](docs/05-tech-stack.md#security-29-december-2026)) |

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

Other trade-offs: the whole setup costs about $85 a month. A developer job with an unusual title never reaches the model, and a new kind of fact means paying to read every open ad again. New ads are capped at 50 a day by a counter in PostgreSQL, so the cap survives a restart, and an alarm emails me if a day's spend goes over $5.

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
- The site shows only ads that Claude has read, so it starts empty. Set `ANTHROPIC_API_KEY` before starting Reading, then send the first request in [http/analysis.http](http/analysis.http). This costs real money: about 2 cents per ad.
- Admin pages on your machine: user `admin`, password `local`.
- Tests: `./mvnw -T 1C verify`, with Docker running.

</details>

## About me

I'm Luigi, a backend developer with 2+ years of professional experience in Java and Spring Boot. I currently work on the credit-approval platform at one of Italy's largest banks. JobFinder is the product I took from idea to production on my own: the requirements, the architecture, the infrastructure and everything that keeps it running.

[Get in touch](https://jobfinderfordevs.com/contact) or find me on [LinkedIn](https://www.linkedin.com/in/luigiiorio).
