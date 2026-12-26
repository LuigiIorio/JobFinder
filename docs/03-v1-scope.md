# v1 scope

## Goal
The smallest version that works end to end: it collects real postings, analyzes them, filters them and shows them to me. Online and on my CV as soon as possible.

## In v1
- Sources: Greenhouse and Lever only, with a list of about 100 European tech companies.
- Refresh: one automatic check per day. New postings are added, closed ones disappear. A company that fails is retried a few times on the same day.
- Roles: software developer only. A cheap title filter (keywords, no LLM) removes non-developer roles during the sync, before saving: they never enter the database. The analysis then checks the role again on the full text.
- Analysis: an LLM (Claude API) reads each posting once and returns structured facts (JSON) with YES / NO / UNKNOWN for each. Results are saved; a posting is analyzed again only if its text changes.
- Filters: location (one or more countries, or one or more cities, or all of Europe, R10), seniority, languages, relocation, each with strict / weak / off. The "How filters work" page (R9) is built together with them.
- Features: quick summary card (R3), new only (R5), applied/hidden (R6), original link (R7), needs review (R8), freshness label (R11).
- Quality: 50 postings judged by me; an automated test compares my verdicts with the app's.
- One user (me), no login. My filters and applied/hidden postings are saved in the database.
- Interface: simple server-side pages (Spring + Thymeleaf) and a REST API documented with Swagger.
- Docker: only PostgreSQL runs in Docker during development, and it starts automatically with the app (spring-boot-docker-compose). The app runs from IntelliJ and moves to Docker before the AWS deploy.
- Tests run on GitHub Actions; deployed to AWS as soon as the first end-to-end version works.

## After v1
- Lever companies hosted on its separate EU server (api.eu.lever.co). None of the companies checked so far uses it.
- Ordering by preferences (R2)
- Filters for agencies, freelance, on-call
- More sources (Ashby, Personio, Workday...)
- Title filter in other languages (Entwickler, Développeur...). Not needed in v1: on 4,430 Greenhouse postings, 95% were in English and none of the non-English ones was a developer role. Re-check when adding sources like Personio, using the discarded titles in the logs.
- Multiple users with login
- Kafka, microservices, Kubernetes