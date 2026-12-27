# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

**JobFinder collects developer jobs from the career sites of 154 tech companies, has an AI read every ad in full,
and shows you only the ones that match your requirements, with the reason.**

It covers the places where an EU citizen needs no visa: the EU, Norway, Iceland, Liechtenstein and Switzerland.

**Live: https://jobfinderfordevs.com** (beta)

## Why it exists

Job boards filter by title and city. What decides whether you can apply is buried in the text: years of experience, languages,
relocation. Today the only way to know is to open hundreds of ads and read them one by one.

## How it works

```mermaid
flowchart LR
    B[Greenhouse and Lever<br>job boards] -->|twice a day| S[Sync<br>developer jobs, allowed countries]
    S --> DB[(PostgreSQL)]
    DB -->|ads never read, or changed| A[Analysis]
    A <-->|text of the ad / facts| C[Claude]
    A -->|facts, each with its origin| DB
    DB --> F[Filters<br>plain Java, no AI]
    F --> P[Results page]
```

1. **Sync**: twice a day it downloads the open postings, adds the new ones, updates the changed ones and closes the ones that disappeared.
   Two cheap filters, on title and place, drop what is clearly not a developer job or not in an allowed country.
2. **Analysis**: Claude reads each ad once and returns facts: years, level, languages, place, relocation, work mode, technologies.
3. **Filters**: plain Java compares the facts with your filters. A filter can be strict, weak or off (the place is never off), and each job says why it matches.

Some numbers (27 December 2026): 1,630 open postings, 0.019 dollars to read one, 238 automated tests.

## Main decisions

Each one has its reasons and the options I rejected in [docs](docs).

| Decision | Why | What it costs |
|---|---|---|
| The AI extracts facts, the code decides | An ad is read and paid once, then everybody can filter it in any way. The rules are testable | A new fact means reading every ad again |
| Every fact shows where it comes from | When the ad says it, the app shows the sentence and checks that it really is in the ad. If the AI made it up, the whole answer is rejected | Some readings are paid twice |
| "The ad does not say it" is an answer | A missing fact is never guessed. You choose what to do with it: strict hides the job, weak shows it | One more idea to explain to the user |
| Model chosen by measuring | Three models read the same ads. I took the most accurate one, not the cheapest ([results](docs/05-tech-stack.md)) | About 0.27 dollars a day more than the second one |
| A limit on the money, saved in the database | At most 50 paid readings a day, even after a restart or with more copies of the app | The old ads need more than a month |
| One sync at a time, with a lock in PostgreSQL | It holds for all the copies of the app. If a copy dies, the lock is free again on its own | The lock keeps one database connection busy |
| No memory in the app | Filters live in the browser, so any copy can answer any click | The filters do not follow you to another device |
| Containers on AWS Fargate, managed database | Updates without stopping, more copies during a peak | About three times the price of a single server |
| A modular monolith | One application to build, test and run, split in packages by feature | Parts cannot grow separately, and today they do not need to |

More: [what the app must do](docs/02-requirements.md), [data model and rules](docs/04-domain-model.md),
[tech choices](docs/05-tech-stack.md), [AWS setup](infra/README.md), [roadmap](docs/06-roadmap.md).

## Stack

Java 25, Spring Boot 4 (Web, Data JPA, Security, Actuator), PostgreSQL 18, Flyway, Thymeleaf, Claude API,
JUnit, Mockito and Testcontainers, Docker, GitHub Actions, AWS (ECS Fargate, RDS, CloudFormation: written, not launched yet).

## How it is built

I decide what the app does, the data model, what happens when something fails and which trade-offs to accept.
[Claude Code](https://claude.com/claude-code) writes the code. The decisions, with the rejected options, are in [docs](docs).

## Run it

You need Java 25, and Docker Desktop running: the app starts its PostgreSQL database on its own.

    ./mvnw spring-boot:run

Then open http://localhost:8080/ and set your filters at the top of the page.

- While the app is on, it downloads the postings every day at 07:00 and 19:00 (Berlin time). If it was off at those times, it catches up
  when it starts. To do it right away: `POST /sync` (`http/sync.http`)
- The page shows only the ads already read by Claude. To have a few read: set the environment variable `ANTHROPIC_API_KEY`,
  then use `http/analysis.http`. **It spends real money**: the answer says how much
- Commands and service pages (`/sync`, `/analysis`, `/analyses`, `/companies/failing`) ask for a password.
  On your PC it is user `admin`, password `local`
- Also open: http://localhost:8080/how-jobfinder-works (the app in a few words) and http://localhost:8080/jobs (the open postings as JSON)
- Tests: `./mvnw verify` (Docker must be running)
