# Roadmap

**Where we are (28 December 2026):** the app is online in beta at [jobfinderfordevs.com](https://jobfinderfordevs.com), with three services and Kafka.
**Four steps are missing to close v1.** Next one: the new job boards.

| | |
|---|---|
| [v1](#v1-what-is-missing) | 4 steps missing |
| [v2](#v2) | Kafka and the three services are done. The rest starts after v1 |
| [Deadlines](#deadlines) | The first one: early January 2027 |
| [Done](#done) | What the app can do today |

The reasons and the details are in the linked documents.

## v1: what is missing

In this order.

1. **New job boards**, besides Greenhouse and Lever. The research is done (numbers, costs, rules of each one; it is only on my PC), and my choice is missing.
   - The same job found on two job boards becomes one card. Today only the ads of the same company on the same job board are put together
     ([rule](02-requirements.md#the-same-job-in-many-places-r20)): to decide how to recognize the same company on two of them, and how not to pay for the same ad twice.
2. **Reading of all the ads**, of the old and the new job boards, in blocks ([rules](04-domain-model.md#rules), [commands](../infra/README.md#reading-the-old-ads)).
   - The first block, of 50 ads, is only to see that the command works online: the quality is already proved, 50 ads out of 50. No block has ever been read, and
     `infra/read-old-ads.ps1` was never tried on the live site.
   - Needed first: a top-up of the Claude credit. The old ads cost about 29 dollars, the new job boards come on top. For the first block alone (1.30 dollars at most) the credit left is enough.
   - The last block stops at 30 dollars, a limit made for the old ads only: to raise with the new job boards (`jobfinder.analysis.blocks.max-dollars`).
   - Today the app starts a block only after the one before was checked by a second AI and approved by me. The check costs nothing.
     To decide before starting: what happens if a block goes badly. The choices: read the whole block again, go on with corrected instructions, or read again only the wrong ads.
     The command that reads again takes all the ads read with older instructions, not one block.
3. **Automatic reading on** (`jobfinder.analysis.automatic`): new ads are read on their own. With `jobfinder.beta=false` in the site "Beta" goes away and the filter "Last 24 hours" comes back.
4. **Final README.** With this v1 is closed.

## v2

I decide the order each time.

- **Kafka and three services**: done, 28 December 2026 ([decisions and how it works](07-services.md)).
- **New job boards**: moved up, it is step 1 of v1.
- **Second round on the site**, after I have used it for a while. The first two points:
  - "Log in to keep track of your applications" is shown once, not on every ad.
  - On the page of an ad, the three blocks "What the ad says", "Other facts" and "The ad" become one: at the top the table of the facts, the same for everybody and not customizable, and under it the text.
    It changes [R14](02-requirements.md#user-stories): the table no longer compares the ad with the filters of the visitor.
- **More companies**: at least a few hundred ([brief](01-product-brief.md)).
- **Kubernetes**: to decide at the end.

**Not planned**, neither in v1 nor in v2: an email with the new ads (the site already shows them), the "needs review" list, the order by preferences, the filters for agencies, freelance and on-call.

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
- 154 tech companies that hire developers in Europe, from Greenhouse and Lever ([which ones](03-v1-scope.md#in-v1)).
- Every day at 07:00 and 19:00 (Berlin): new ads in, changed ones updated, closed ones out. A company that fails is tried again ([rules](04-domain-model.md#rules)).
- Only developer jobs, only in countries where an EU citizen needs no visa.

**Reading them**
- Claude (Opus 5.6) reads an ad once and saves its facts, each one with the sentence it comes from. For now only by my command ([choice of the model](05-tech-stack.md#comparison-of-the-models-27-december-2026)).
- Quality check passed: 50 ads out of 50 without a mistake ([how, and what it does not prove](03-v1-scope.md#quality-check-the-rules-28-december-2026)).
- 100 ads read online, and read again with the last rules (1.91 dollars).
- Ready and off: the reading in blocks, the check with a second AI, the automatic reading.

**The site**
- A card for each job, one card for the same job in many places, and a page with the whole ad ([R3, R14, R20](02-requirements.md#user-stories)).
- Filters on place, years, relocation, level and languages, with the reason of each match ([logic](02-requirements.md#filter-logic)).
- Login with Google and GitHub, tried by me with both. Three states for each ad: available, Applied, Hidden ([rules](02-requirements.md#login-r17)).
- "How JobFinder works", "Contact" and "Privacy" pages, light and dark, on computer and phone.
- A public page with the [REST API](https://jobfinderfordevs.com/swagger-ui.html).

**Under the hood**
- Three services that talk through Kafka, each with its own database ([why, and what was checked](07-services.md)).
- Everything on AWS written in files. A push with green tests goes online on its own, without stopping the site ([setup](../infra/README.md)).
- Alarms by email if a service, Kafka, the collection or the money goes wrong.
- One test on GitHub failed once, on 28 December 2026, and passed the second time with the same code. Not found yet: if it happens again, the page of the run names it.
