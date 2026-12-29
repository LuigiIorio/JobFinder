# Roadmap

**Where we are:** the app is online at [jobfinderfordevs.com](https://jobfinderfordevs.com), with three services, Kafka and about 2,080 companies. The "Beta" label stays also after v1 is closed: the app is new, and it asks to report what looks wrong.

| | What |
|---|---|
| **Done** | Site with filters, login, Applied and Hidden · "Feedback" on every page, with an email when one arrives · about 2,080 companies from Greenhouse, Lever and Ashby, downloaded twice a day · all the old ads read by Claude, and the new ones read on their own · three services with Kafka on AWS · README |
| **Missing to close v1** | Delete the old tables of the site, in early January 2027 · My CV |
| **After** | A cheaper setup on AWS · v2: a filter by programming language, maybe Personio |

With the CV v1 is closed and the app stops there. Then: [v2](#v2), [deadlines](#deadlines), [done](#done). The reasons and the details are in the linked documents.

## v1: what is missing

- **The old tables of the site** are the way back after the move to three services, so they stay some more days ([details](07-services.md#after-the-launch)).
- **My CV.**

## v2

Later, after v1.

- A filter by programming language.
- Personio, maybe. Workable, Teamtailor and the other job boards: no.

**Not planned**: an email with the new ads (the site already shows them), the "needs review" list, the order by preferences, the filters for agencies, freelance and on-call.

## Deadlines

- **Early January 2027, clean up after the move to three services**: a migration deletes the old tables of the site, which until then are the way back ([details](07-services.md#after-the-launch)).
- **2028**: the old way to read a filter cookie that still has strict/weak/off for level and languages can be deleted (`FilterCookie`).

No date: the AWS key of `jobfinder-deploy` stays as long as the app is being developed ([why](03-v1-scope.md#online-decisions-27-december-2026)).

## Done

**Collecting the ads**
- About 2,080 companies with jobs in Europe, from Greenhouse, Lever and Ashby ([which ones](03-v1-scope.md#in-v1)). At the launch they were 154.
- Every Monday GitHub looks for new companies and opens a pull request with them ([how](03-v1-scope.md#new-companies-every-week-decisions-29-december-2026)).
- Every day at 07:00 and 19:00 (Berlin): new ads in, changed ones updated, closed ones out. A company that fails is tried again ([rules](04-domain-model.md#rules)).
- Only jobs where one writes code ([which ones](03-v1-scope.md#title-filter-every-job-where-one-writes-code-29-december-2026)), only in countries where an EU citizen needs no visa.

**Reading them**
- Claude (Opus 5.6) reads an ad once and saves its facts, each one with the sentence it comes from ([choice of the model](05-tech-stack.md#comparison-of-the-models-27-december-2026)).
- Quality check passed: 200 readings checked, 3 real mistakes, all about the place and now corrected. The first 50 had none ([how, and what it does not prove](03-v1-scope.md#quality-check-the-rules-28-december-2026)),
  the other 150 come from the three blocks of old ads ([the mistakes](04-domain-model.md#rules)).
- 100 ads read online, and read again with the last rules (1.91 dollars).
- The old ads read in blocks, for about 30 dollars, with 50 ads of each block checked by a second AI. The new ones are read on their own after each download.

**The site**
- The list on the left and the ad on the right, 25 jobs at a time. One card for the same job in many places, with "Hide all" ([R14, R20, R21](02-requirements.md#user-stories)).
- One table of the facts for each ad, the same for everybody, with the sentences they come from. It is not compared with the filters of who is looking.
- Five filters with one rule: place, level, languages, work mode, relocation. One line says how many jobs do not say what was asked ([logic](02-requirements.md#filter-logic)).
- Login with Google and GitHub, tried by me with both. Three states for each ad: available, Applied, Hidden ([rules](02-requirements.md#login-r17)).
- A picture for shared links that shows the title of an ad next to what it really asks for, and `robots.txt` and `sitemap.xml` with the fixed pages and about 20 lists for Google ([which ones](02-requirements.md#lists-for-search-engines-r25)). The pictures and the video for the LinkedIn post are ready, not published.
- The logo is a white "j" with a green dot on blue: at the top of every page, on the tab of the browser, in the picture for shared links and in the README.
- "How JobFinder works", "Contact" and "Privacy" pages, light and dark. Made for the computer: on the phone it must only not break.
- "Apply" asks the job board if the ad is still there, at the moment of the click: a closed ad says so ([why](04-domain-model.md#rules)).
- Each tab has its own filters, because they are in its address ([why](02-requirements.md#filter-logic)).
- Light or dark like the device, or as the visitor chooses with a button at the top right of every page. The browser remembers it, without a login ([R24](02-requirements.md#light-or-dark-r24)).
- The site is fast also for the first visitor after an update: it opens its own pages before it gets visitors.
- A private page counts the visitors, the ads opened and the clicks on "Apply", without cookies and without saving who they are ([rules](04-domain-model.md#visits)).

**Under the hood**
- Three services that talk through Kafka, each with its own database ([why, and what was checked](07-services.md)). The first download with all three, on 28 December 2026 at 19:00, went well.
- Everything on AWS written in files. A push with green tests goes online on its own, without stopping the site ([setup](../infra/README.md)).
- The three services run also on Kubernetes, on my PC and in a check on GitHub. Online they stay on ECS ([why](07-services.md#on-kubernetes)).
- A security check of the site, the libraries and the updates from GitHub, with what it changed, a limit to the requests of one computer included ([what protects the site](05-tech-stack.md#security-29-december-2026)).
- A trial to break the site on a local copy, on 29 December 2026: 30 made-up visitors in a real browser that clicked at random more than 10,000 times, up to 200 made-up users together, the database stopped, slow lines.
  What broke is corrected, with a test for each thing except a few lines of the scripts in the page, tried by hand. One copy of the site holds about 75 people who click all the time.
- Alarms by email if a service, Kafka, the collection or the money goes wrong.
- One test on GitHub failed once, on 28 December 2026, and passed the second time with the same code. Not found yet: if it happens again, the page of the run names it.
