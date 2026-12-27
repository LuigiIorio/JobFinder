# v1 scope

## Goal
The smallest version that works end to end: it collects real postings, analyzes them, filters them and shows them to me. Online and on my CV as soon as possible.

## In v1
- Sources: Greenhouse and Lever only, with a list of about 150 tech companies that hire developers in the allowed countries (R4). The company itself can be from anywhere: what counts is where the job is.
- Which companies: consulting companies are in the list, because their jobs are developer roles too.
  Only recruiting agencies, body rental and freelance work are left out. What counts is the job, not what
  the company sells: Malt is a freelance marketplace, but its postings are for its own employees, so it stays.
- Refresh: two automatic checks per day, at 19:00 and 07:00 (Berlin). New postings are added, closed ones disappear. A company that fails is retried a few times after each check.
  Why 19:00: 87% of the postings are out by then (934 open postings of the last 90 days), so in the evening I can already apply to the ones of the day. Why also 07:00: it adds the ones published in the late evening.
  Rejected: a sync every hour. The app would see a change within 1 hour instead of 12 at most, but the benefit is too small for v1, with 12 times more requests to the job boards.
- Roles: software developer only. A cheap title filter (keywords, no LLM) removes non-developer roles during the sync, before saving: they never enter the database. The analysis then checks the role again on the full text.
- Places: allowed countries only (R4). A cheap location filter (names of countries and cities, no LLM) removes the postings that are clearly elsewhere during the sync, before saving, so we never pay to analyze them. When in doubt the posting is saved and the analysis decides on the full text.
- Analysis: an LLM (Claude API) reads each posting once and returns structured facts (JSON) with YES / NO / UNKNOWN for each. Results are saved; a posting is analyzed again only if its text changes. Accuracy matters more than cost: the model is Opus 5.6, chosen after comparing it with Sonnet 5.6 and Haiku 5.5 (why in 05-tech-stack.md), and the 50-posting check says whether it is good enough. It is a setting (jobfinder.analysis.model).
- Spending limit: Claude reads at most 50 postings a day for now (configurable), counting the ones started by hand and the automatic ones together. The others wait for the next day (rules in 04-domain-model.md).
- When the money is spent: the automatic analysis stays off until the quality check, also when the app is online in beta. During the development Claude reads only one trial of 100 postings, to have real data for the results page and the filters. The old postings are read when the app is ready to be really used.
- Filters: location (one or more countries, or one or more cities, or all the allowed countries, R10), years of experience (from a minimum to a maximum), level (with a filter on the years, only for the ads that do not say them), languages, relocation, each with strict / weak / off (rules in 02-requirements.md). The first version of the page that explains them is built together with them.
- "How JobFinder works" page (R9), before the app goes online: where the jobs come from, how often they are updated, what the AI does and what it can get wrong, how the filters work (a table with an example for each filter). As few words as possible. Linked at the top of every page.
- "Contact" page (R15), online before the post on LinkedIn: my email, LinkedIn and GitHub. Linked at the top of every page.
- Beta: the app goes online with the automatic reading still off, until the quality check. The "How JobFinder works" page says it openly, with a "Beta" label and one line: new jobs are collected, but they wait to be read.
  Why: the app is online early, and no money is spent before I know that the analysis is good enough.
  What follows: the jobs shown are only the ones already read. They disappear when they close, and new ones appear only if I start a reading by hand.
- Features: quick summary card (R3), new only (R5), applied/hidden (R6), original link (R7), needs review (R8), freshness label (R11), number of postings waiting for analysis (R12), warning on changed postings (R13), posting page with the table of my filters (R14).
- Quality: 50 postings judged by me; an automated test compares my verdicts with the app's. The first 30 are chosen (table quality_posting): clear developer titles, open, in allowed countries, one per company, with junior, mid and senior roles.
- One user (me), no login. My filters and applied/hidden postings are saved in the database.
- Interface: simple server-side pages (Spring + Thymeleaf) and a REST API documented with Swagger.
- Docker: only PostgreSQL runs in Docker during development, and it starts automatically with the app (spring-boot-docker-compose). The app runs from IntelliJ and moves to Docker before the AWS deploy.
- Tests run on GitHub Actions; deployed to AWS as soon as the first end-to-end version works.

## After v1
- Lever companies hosted on its separate EU server (api.eu.lever.co): at least Prima, TomTom, XM, Siteimprove and Silverfin. The app reads only the main server for now.
- Ordering by preferences (R2)
- Tech stack on the card: the technologies of the user's preferences come first.
- One card for the same job published once per country (numbers and reasons in 04-domain-model.md). In v1 there is one card for each ad.
- Filters for agencies, freelance, on-call
- More sources (Ashby, Personio, Workday...)
- Title filter in other languages (Entwickler, Développeur...). Not needed in v1: on 4,430 Greenhouse postings, 95% were in English and none of the non-English ones was a developer role. Re-check when adding sources like Personio, using the discarded titles in the logs.
- Multiple users with login
- Kafka, microservices, Kubernetes