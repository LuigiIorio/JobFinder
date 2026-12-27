# Roadmap to v1

Ordered steps to reach the v1 in 03-v1-scope.md. Each step says what the app can do once it is done.

- [x] **Live postings**: the app downloads the open postings of a few Greenhouse companies and shows them as JSON (`/jobs`).
- [x] **Database ready**: PostgreSQL starts with the app, and the tables for companies and postings are created automatically.
- [x] **Saved postings**: a sync, started by hand with `POST /sync`, stores new postings, updates changed ones and closes the ones that disappeared. Invalid postings are skipped, and each sync ends with a summary per company.
- [x] **Automatic checks**: tests run on GitHub Actions on every push.
- [x] **Developer roles only**: a cheap title filter drops non-developer postings during the sync, before they are saved.
- [x] **Daily refresh**: the sync runs on its own every day at 07:00 and 19:00 (Berlin time; it was only 06:00 at first). If one company fails, the others are still updated.
  Failed companies are tried again every hour, at most 3 times for each scheduled sync, and after 3 days of failures the log shows an ERROR. If the app was off at 07:00 or 19:00, it catches up at the next start.
- [x] **Failing companies list**: `GET /companies/failing` lists the companies whose sync is failing and since when, so I don't have to search the logs.
  Also done here: `GET /jobs` now shows the open postings saved in the database, not the live ones from Greenhouse.
- [x] **Lever**: postings also come from companies that use Lever. The first five are Pigment, FINN, Malt, Swile and Brevo.
- [x] **100 companies**: the app checks 154 tech companies that hire developers in Europe.
- [x] **Allowed countries only**: a cheap location filter drops the postings in places where an EU citizen needs a visa (UK, US...), before they are saved. Unclear locations pass, and the analysis decides later.
- [ ] **Analysis**: Claude reads each posting once and saves its facts (years, languages, relocation, work mode...) as YES / NO / UNKNOWN. A posting is analyzed again only if its content changes. It also finds out where the job can be done when the location is unclear; if it cannot, the posting goes to "needs review".
  It runs after each sync, and failed analyses are tried again on their own (rules in 04-domain-model.md).
  Done: the code, with tests on fake answers, and a limit of 50 analyses a day, by hand and automatic together. The model is a setting, and `POST /analysis/comparison` has the models read the same postings. Compared twice: three models on 20 postings, then Sonnet and Opus on 30 developer postings (results in 05-tech-stack.md): the model is Opus 5.6. The instructions no longer take English for required just because the ad is in English (not tried with Claude yet: it costs money). The trial on 100 real postings is done (1.89 dollars, results in 05-tech-stack.md) and gives the data to build the results page and the filters. Missing: turning on the automatic analysis and reading the old postings, only after the quality check.
- [x] **Results page**: a web page shows each posting as a short card (R3) with a link to the original ad (R7) and a freshness label (R11), and can show only new postings (R5). It shows only analyzed postings, says how many are waiting (R12) and warns when the text of a posting has changed (R13).
  "New" means found by the app in the last 24 hours or 7 days; for a company just added, the published date counts (R5).
  A job published once per country has one card for each ad (why in 04-domain-model.md).
  The card shows the first 6 technologies of the ad, plus "+N" (R3).
- [x] **Filters**: I set location (R10), years of experience (from a minimum to a maximum), level, languages and relocation, each strict / weak / off. Every posting gets a verdict with its reason, and a page explains how the filters work. When I click a posting, its page starts with a table that shows how it matches my filters and why (R14). That page also shows all the technologies (R3).
  With a filter on the years, the level counts only for the ads that do not say them. In strict mode the page says how many jobs are hidden because the ad does not say something, and for which filter.
  The rules and their reasons are in 02-requirements.md.
- [x] **How JobFinder works**: one page, linked at the top of every page, explains in the simplest words where the jobs come from, how often they are updated, what the AI does and what it can get wrong, and how the filters work, with a table: one row for each filter, and an example of strict, weak and off (R9). As few words as possible. A "Beta" label and one line say openly that new jobs wait to be read. It takes the place of "How filters work".
  The Beta label goes away on its own when the automatic reading is turned on.
- [x] **Online (beta)**: https://jobfinderfordevs.com. The app runs in Docker on AWS. The automatic reading is still off, until the quality check. An ERROR in the log sends me an email.
  Decided (reasons in 03-v1-scope.md): the commands and the service pages are behind a password, with Spring Security, and online no command can raise the limit of 50 readings a day; everybody sees the whole text of the ads; the site has its own domain, jobfinderfordevs.com; the app and the database run in services managed by AWS, with more than one copy of the app when needed; every visitor has their own filters, saved in their browser.
  Done: the app is ready to go online. It runs in Docker, commands and service pages ask for the password, the filters are in the browser, and the locks are in the database. Tried with two copies on the same database: only one does the sync, and if it is killed halfway the other one finishes the work.
  Also done: everything on AWS is written in files, ready to launch (infra/README.md): app, database, https, emails when something breaks, email at 70% of the credits, update after every push with green tests, copy of the local database.
  A first draft of the new README is written, with the link to the site. It still needs a screenshot.
  The limited user is connected (27 December 2026): it reaches the services of JobFinder in Stockholm, and AWS refuses it users, keys, costs, plan and other regions. Two emails about money are on: at 70% of the 100 dollars of credits, and when one month costs more than 80 dollars.
  Online since 27 December 2026, with the local database copied and https. Tried on the real site: Fargate works on the Free plan, the commands are refused without the password, each visitor keeps their own filters, the "site down" email was sent while the app was starting for the first time, and an update did not stop the site (199 good answers out of 199, one call a second).
- [ ] **Before the AWS credits run out**: decide whether to keep this setup (about 59 dollars a month in Stockholm) or a cheaper one. The email at 70% of the credits says when. Without a decision AWS closes the account and the site goes down (03-v1-scope.md).
- [ ] **Before the Claude key expires** (30 days after its creation, about the end of January 2027): create a new key in the Claude Console and save it with `infra/save-secrets.ps1 -NewClaudeKey`, which checks it, saves it and restarts the app.
  How I know: Anthropic sends an email to who created the key, before it expires. If it expires anyway, the site stays on but new jobs are not read: when the automatic reading is on, after 5 postings in a row without an answer the app writes an ERROR, and the ERROR sends me an email.
- [ ] **Contact**: a page with my email, LinkedIn and GitHub, linked at the top of every page (R15). It must be online before the post on LinkedIn.
  Done: the page is at /contact, with my email and GitHub. Missing: the address of my LinkedIn profile.
- [ ] **Applied, hidden, needs review**: I can mark postings as applied or hidden (R6) and see a separate "needs review" list (R8).
- [ ] **API docs**: the REST API is documented with Swagger.
- [ ] **Quality check**: 50 postings judged by me; an automated test checks that the app agrees at least 9 times out of 10.
  Done: the first 30 postings are chosen, with a copy of their text. Missing: 20 more, and my verdicts.
  When it passes: the automatic reading is turned on, and the "Beta" label goes away.
  At the end of the beta: delete the AWS key of jobfinder-deploy (it is created again in 2-3 minutes if needed).
