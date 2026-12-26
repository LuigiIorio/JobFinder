# Roadmap to v1

Ordered steps to reach the v1 in 03-v1-scope.md. Each step says what the app can do once it is done.

- [x] **Live postings**: the app downloads the open postings of a few Greenhouse companies and shows them as JSON (`/jobs`).
- [x] **Database ready**: PostgreSQL starts with the app, and the tables for companies and postings are created automatically.
- [x] **Saved postings**: a sync, started by hand with `POST /sync`, stores new postings, updates changed ones and closes the ones that disappeared. Invalid postings are skipped, and each sync ends with a summary per company.
- [x] **Automatic checks**: tests run on GitHub Actions on every push.
- [x] **Developer roles only**: a cheap title filter drops non-developer postings during the sync, before they are saved.
- [ ] **Daily refresh**: the sync runs on its own once a day.
- [ ] **Lever**: postings also come from companies that use Lever.
- [ ] **100 companies**: the app checks about 100 European tech companies.
- [ ] **Analysis**: Claude reads each posting once and saves its facts (years, languages, relocation, work mode...) as YES / NO / UNKNOWN. A posting is analyzed again only if its content changes.
- [ ] **Results page**: a web page shows each posting as a short card (R3) with a link to the original ad (R7), and can show only new postings (R5).
- [ ] **Filters**: I set location (R10), seniority, languages and relocation, each strict / weak / off. Every posting gets a verdict with its reason, and a page explains how the filters work (R9).
- [ ] **Online**: the app runs in Docker on AWS. `POST /sync` is protected or removed before that.
- [ ] **Applied, hidden, needs review**: I can mark postings as applied or hidden (R6) and see a separate "needs review" list (R8).
- [ ] **API docs**: the REST API is documented with Swagger.
- [ ] **Quality check**: 50 postings judged by me; an automated test checks that the app agrees at least 9 times out of 10.
