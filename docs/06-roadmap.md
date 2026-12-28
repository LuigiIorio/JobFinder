# Roadmap

**Where we are (28 December 2026):** the app is online in beta at [jobfinderfordevs.com](https://jobfinderfordevs.com), with three services, Kafka and about 2,080 companies.
The steps to close v1, in this order:

| Step | What | Status |
|---|---|---|
| 1 | Clean up after Kafka, and check of the collection of 19:00 | the collection went well (28 December 2026). Still to delete: the old tables of the site, in early January 2027 |
| 2 | "Ashby": about 1,900 more companies, also on Greenhouse and Lever (about 2,080 in all), and a stricter filter on the titles | done, online since 28 December 2026 |
| 3 | Second round on the site | done, online since 28 December 2026. A third one too: an example at the first visit, How it works, the age of the jobs, clean titles. Then a shorter ad, with "Summary" and "Full ad" that can be closed |
| 4 | Site and Ashby online, one at a time: the site first | done, 28 December 2026 |
| 5 | Programming language required, marked by Claude as a fact, without a filter | done, online since 28 December 2026 |
| 6 | Top-up of the Claude credit, about 70 dollars, and reading of all the ads in 4 blocks | to do |
| 7 | Automatic reading on, "Beta" off by hand, the filter "Last 24 hours" comes back | to do |
| 8 | Final README, then my CV | the README is done, the CV is to do |

With step 8 v1 is closed and the app stops there. Then: [v2](#v2), [deadlines](#deadlines), [done](#done). The reasons and the details are in the linked documents.

## v1: what is missing

- **1. Clean up after Kafka.** The first collection with the three services finished in 3 minutes: 153 companies out of 154 answered, and every change arrived on the site ([what was checked](07-services.md)).
  The old tables of the site are the way back, so they stay some more days ([details](07-services.md#after-the-launch)).
- **2. Ashby.** Done ([which companies and why](03-v1-scope.md#job-boards-and-companies-decisions-28-december-2026)). The same job found on two job boards becomes one card ([rule](02-requirements.md#the-same-job-in-many-places-r20)).
- **3. Second round on the site.** Done: it was in v2, now it is in v1. What changed is in [Done](#done), and the rules are in the [requirements](02-requirements.md#filter-logic).
- **5. Programming language.** Done. It shows only the languages one must know ([rules](02-requirements.md#the-ad-r14)). It came before step 6 because a new fact means reading every ad again, and paying again.
- **6. Reading of all the ads** ([rules](04-domain-model.md#rules), [commands](../infra/README.md#reading-the-old-ads)).
  - The blocks: 50, 100, 200, then all the others. If a block goes badly we stop, and I decide. The command that reads again takes all the ads read with older instructions, not one block.
  - Why about 70 dollars and not 35: with Ashby the ads to read are about 3,000, at about 0.023 dollars each. The limit of the last block is now 80 dollars
    (`jobfinder.analysis.blocks.max-dollars`).
  - For the first block alone (1.50 dollars at most) the credit left is enough.
  - The first block also shows that the command works online: `infra/read-old-ads.ps1` was never tried on the live site. The quality is already proved, 50 ads out of 50.
  - The app starts a block only after the one before was checked by a second AI and approved by me. The check costs nothing. It stays so for every block.
- **7. Automatic reading** (`jobfinder.analysis.automatic`): new ads are read on their own. "Beta" does not go away on its own: I turn it off by hand (`jobfinder.beta=false` in the site).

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
