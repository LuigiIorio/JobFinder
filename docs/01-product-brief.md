# Product Brief (draft v0.1)

## Problem
Developers looking for a job in Europe lose hours every week. Job boards show thousands of postings, but their filters often do not match what the ad asks for. The constraints that actually matter are buried in the full text: years of experience required, local language, residence requirements, on-call duties, recruiting agencies. The only way today is to read hundreds of postings by hand.

## Target user
Software developers (starting with junior and mid backend developers) looking for a job in Europe: in their own country or in any country where an EU citizen can work without a visa.

## Where the jobs are
Only places where an EU citizen needs no visa and no sponsorship: the EU, Norway, Iceland, Liechtenstein and Switzerland (below: "allowed countries"). The UK is out: since Brexit it needs a visa.

## Solution
A web app that collects job postings directly from companies' public hiring systems (Greenhouse, Lever and Ashby), reads the full text, extracts the key facts (years of experience, required languages, residence/relocation, role type, tech stack, contract type) and shows each user only the postings that pass their filters, with the reason for each result.

## What "it works" means (v1)
- Fresh: the app checks every company at least once a day, so new postings are collected within 24 hours and closed ones disappear. Nobody has to search by hand. A new posting is shown after Claude has read it: by command since 1 January 2027.
- Big enough: it checks about 2,080 companies that hire in the allowed countries.
- Reliable: every posting gets one of three verdicts: passes, fails, or cannot be judged (the place or the role is not clear, or the reading failed). Only the first ones are shown. On a set of 50 postings, judged by me and by a second AI, the app reads every fact that decides the verdict without a mistake in at least 9 postings out of 10. Passed on 28 December 2026 ([result](03-v1-scope.md#the-result-28-december-2026-passed)).

## Out of scope for v1
- Roles other than software developers
- Scraping LinkedIn or any site that forbids it
- Applying to jobs automatically
- Mobile app

## Engineering goals
Built like a production product: automated tests, CI/CD, monitoring, deployed on AWS. It started as a modular monolith, and since 28 December 2026 it is three event-driven services with Kafka ([why and how](07-services.md)). Online it runs on ECS; on Kubernetes it runs on my PC and in the tests ([how](07-services.md#on-kubernetes)).