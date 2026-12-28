# Product Brief (draft v0.1)

## Problem
Developers looking for a job in Europe lose hours every week. Job boards show thousands of postings, but their filters are shallow (title, city). The constraints that actually matter are buried in the full text: years of experience required, local language, residence requirements, on-call duties, recruiting agencies. The only way today is to read hundreds of postings by hand.

## Target user
Software developers (starting with junior and mid backend developers) looking for a job in Europe: in their own country or in any country where an EU citizen can work without a visa. First user: me.

## Where the jobs are
Only places where an EU citizen needs no visa and no sponsorship: the EU, Norway, Iceland, Liechtenstein and Switzerland (below: "allowed countries"). The UK is out: since Brexit it needs a visa.

## Solution
A web app that collects job postings directly from companies' public hiring systems (Greenhouse, Lever, Ashby, Personio and others), reads the full text, extracts the key facts (years of experience, required languages, residence/relocation, role type, tech stack, contract type) and shows each user only the postings that pass their personal checklist, with the reason for each result.

## What "it works" means (v1)
- Fresh: the app checks every company at least once a day, so new postings appear within 24 hours and closed ones disappear. I stop searching by hand.
- Big enough: it checks at least a few hundred tech companies that hire in the allowed countries.
- Reliable: every posting gets one of three verdicts: passes, fails (with the reason), or needs review (with the missing information). On a set of postings I judged myself, the app reads every fact that decides the verdict without a mistake in at least 9 postings out of 10.

## Out of scope for v1
- Roles other than software developers
- Scraping LinkedIn or any site that forbids it
- Applying to jobs automatically
- Mobile app

## Engineering goals
Built like a production product: automated tests, CI/CD, monitoring, deployed on AWS. Designed to evolve from a modular monolith into event-driven services (Kafka) on Kubernetes.