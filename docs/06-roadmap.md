# Roadmap

**Where we are (28 December 2026):** the app is online in beta at [jobfinderfordevs.com](https://jobfinderfordevs.com), with three services, Kafka and about 2,080 companies.

| | What |
|---|---|
| **Done** | Site with filters, login, Applied and Hidden · about 2,080 companies from Greenhouse, Lever and Ashby, downloaded twice a day · three services with Kafka on AWS · quality check of Claude, 50 ads out of 50 · third round on the site and shorter ad · README |
| **In progress** | Reading of the old ads: the first 50 are read and checked by a second AI, and the command to read many together at half price is ready · The collection with less memory: it holds twice the ads, to check at the next download |
| **Missing to close v1** | 1. Read the other old ads, about 2,800 · 2. Turn on the automatic reading of the new ones · 3. "Beta" off, and the filter "Last 24 hours" back · 4. Delete the old tables of the site, in early January 2027 · 5. My CV |
| **After** | Decide on AWS before 15 February 2027, when the credits run out · v2: a filter by programming language, maybe Personio, Kubernetes to decide at the end |

With the CV v1 is closed and the app stops there. Then: [v2](#v2), [deadlines](#deadlines), [done](#done). The reasons and the details are in the linked documents.

## v1: what is missing

- **1. Reading of the old ads** ([rules](04-domain-model.md#rules), [commands](../infra/README.md#reading-the-old-ads)).
  - In blocks. The app starts one only after the one before was checked by a second AI and approved by me. If a block goes badly we stop, and I decide.
  - The first block, 50 ads, cost 1.14 dollars. The second AI agrees on 42 of them, and it can be wrong too: the differences are on work mode and relocation.
  - Many ads together cost half: about 33 dollars for all the others, and not about 65.
  - With the rest of the old ads go the ones read before the last rules, with the command that reads again.
- **2. Automatic reading** (`jobfinder.analysis.automatic`): new ads are read on their own.
- **3. "Beta" off.** It does not go away on its own: I turn it off by hand (`jobfinder.beta=false` in the site).
- **4. The old tables of the site** are the way back after the move to three services, so they stay some more days ([details](07-services.md#after-the-launch)).

## v2

Later, after v1.

- A filter by programming language.
- Personio, maybe. Workable, Teamtailor and the other job boards: no.
- Kubernetes: to decide at the end.

**Not planned**: an email with the new ads (the site already shows them), the "needs review" list, the order by preferences, the filters for agencies, freelance and on-call.

## Deadlines

- **Early January 2027, clean up after the move to three services**: a migration deletes the old tables of the site, which until then are the way back ([details](07-services.md#after-the-launch)).
- **About 21 January 2027, an email from AWS**: 70 dollars of credits are used. It is the moment to decide the next point.
- **End of January 2027, the Claude key expires**: create a new one and save it with `infra/save-secrets.ps1 -NewClaudeKey`
  ([how, and what happens if I forget](../infra/README.md#when-the-claude-key-expires)).
- **About 15 February 2027, the AWS credits run out** (139.03 dollars left on 28 December 2026): decide before then whether to keep this setup, about 84 dollars a month, or a cheaper one.
  Without a decision the site goes down ([details](03-v1-scope.md#online-decisions-27-december-2026)).
- **27 June 2027, the Free plan of AWS ends**, even with credits left.
- **2028**: the old way to read a filter cookie that still has strict/weak/off for level and languages can be deleted (`FilterCookie`).

No date: the AWS key of `jobfinder-deploy` stays as long as the app is being developed ([why](03-v1-scope.md#online-decisions-27-december-2026)).

## Done

**Collecting the ads**
- About 2,080 companies with jobs in Europe, from Greenhouse, Lever and Ashby ([which ones](03-v1-scope.md#in-v1)). At the launch they were 154.
- Every day at 07:00 and 19:00 (Berlin): new ads in, changed ones updated, closed ones out. A company that fails is tried again ([rules](04-domain-model.md#rules)).
- Only developer jobs, only in countries where an EU citizen needs no visa.

**Reading them**
- Claude (Opus 5.6) reads an ad once and saves its facts, each one with the sentence it comes from. For now only by my command ([choice of the model](05-tech-stack.md#comparison-of-the-models-27-december-2026)).
- Quality check passed: 50 ads out of 50 without a mistake ([how, and what it does not prove](03-v1-scope.md#quality-check-the-rules-28-december-2026)).
- 100 ads read online, and read again with the last rules (1.91 dollars).
- Ready and off: the reading in blocks, the check with a second AI, the automatic reading.

**The site**
- The list on the left and the ad on the right, 25 jobs at a time. One card for the same job in many places, with "Hide all" ([R14, R20, R21](02-requirements.md#user-stories)).
- One table of the facts for each ad, the same for everybody, with the sentences they come from. It is not compared with the filters of who is looking.
- Five filters with one rule: place, level, languages, work mode, relocation. One line says how many jobs do not say what was asked ([logic](02-requirements.md#filter-logic)).
- Login with Google and GitHub, tried by me with both. Three states for each ad: available, Applied, Hidden ([rules](02-requirements.md#login-r17)).
- "How JobFinder works", "Contact" and "Privacy" pages, light and dark. Made for the computer: on the phone it must only not break.
- A public page with the [REST API](https://jobfinderfordevs.com/swagger-ui.html).
- The site is fast also for the first visitor after an update: it opens its own pages before it gets visitors.

**Under the hood**
- Three services that talk through Kafka, each with its own database ([why, and what was checked](07-services.md)). The first download with all three, on 28 December 2026 at 19:00, went well.
- Everything on AWS written in files. A push with green tests goes online on its own, without stopping the site ([setup](../infra/README.md)).
- Alarms by email if a service, Kafka, the collection or the money goes wrong.
- One test on GitHub failed once, on 28 December 2026, and passed the second time with the same code. Not found yet: if it happens again, the page of the run names it.
