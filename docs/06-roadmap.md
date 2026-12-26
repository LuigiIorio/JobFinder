# Roadmap to v1

Ordered steps to reach the v1 in 03-v1-scope.md. Each step says what the app can do once it is done.

- [x] **Live postings**: the app downloads the open postings of a few Greenhouse companies and shows them as JSON (`/jobs`).
- [x] **Database ready**: PostgreSQL starts with the app, and the tables for companies and postings are created automatically.
- [x] **Saved postings**: a sync, started by hand with `POST /sync`, stores new postings, updates changed ones and closes the ones that disappeared. Invalid postings are skipped, and each sync ends with a summary per company.
- [x] **Automatic checks**: tests run on GitHub Actions on every push.
- [x] **Developer roles only**: a cheap title filter drops non-developer postings during the sync, before they are saved.
- [x] **Daily refresh**: the sync runs on its own every day at 06:00 (Berlin time). If one company fails, the others are still updated.
  Failed companies are retried every hour, at most 3 times a day, and after 3 days of failures the log shows an ERROR. If the app was off at 06:00, it catches up at the next start.
- [x] **Failing companies list**: `GET /companies/failing` lists the companies whose sync is failing and since when, so I don't have to search the logs.
  Also done here: `GET /jobs` now shows the open postings saved in the database, not the live ones from Greenhouse.
- [x] **Lever**: postings also come from companies that use Lever. The first five are Pigment, FINN, Malt, Swile and Brevo.
- [x] **100 companies**: the app checks 154 tech companies that hire developers in Europe.
- [x] **Allowed countries only**: a cheap location filter drops the postings in places where an EU citizen needs a visa (UK, US...), before they are saved. Unclear locations pass, and the analysis decides later.
- [ ] **Analysis**: Claude reads each posting once and saves its facts (years, languages, relocation, work mode...) as YES / NO / UNKNOWN. A posting is analyzed again only if its content changes. It also finds out where the job can be done when the location is unclear; if it cannot, the posting goes to "needs review".
- [ ] **Results page**: a web page shows each posting as a short card (R3) with a link to the original ad (R7) and a freshness label (R11), and can show only new postings (R5).
- [ ] **Filters**: I set location (R10), seniority, languages and relocation, each strict / weak / off. Every posting gets a verdict with its reason, and a page explains how the filters work (R9).
- [ ] **Online**: the app runs in Docker on AWS. `POST /sync` is protected or removed before that. An ERROR in the log sends me an email.
- [ ] **Applied, hidden, needs review**: I can mark postings as applied or hidden (R6) and see a separate "needs review" list (R8).
- [ ] **API docs**: the REST API is documented with Swagger.
- [ ] **Quality check**: 50 postings judged by me; an automated test checks that the app agrees at least 9 times out of 10.
