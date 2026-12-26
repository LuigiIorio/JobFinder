# Requirements (v1)

## User stories
- R1 Filters: as a user I set filters (location, seniority/max years of experience, required languages, relocation/residence, no agencies, no freelance, no on-call). Each filter has a mode (strict, weak, off) that decides which postings I see: see "Filter logic".
- R2 Preferences: as a user I set preferences (tech stack, e.g. Java; hybrid/remote; product company). They never hide postings, they only affect the order. How the order works is to be defined.
- R3 Quick summary: for every posting I see a short card with years required, languages, tech stack, work mode, relocation/residence, contract type, and the verdict with its reason.
- R4 One place: I search all the allowed countries in one place, software developer roles only. Allowed countries: where an EU citizen needs no visa (the EU, Norway, Iceland, Liechtenstein, Switzerland). Not the UK. The only mandatory filter is location.
- R5 New only: I can see only postings published in the last 24 hours or 7 days.
- R6 Applied/hidden: I can mark a posting as applied or hide it, so it never comes back.
- R7 Original link: every posting links to the original ad on the company's careers site.
- R8 Needs review: postings with missing information can be shown in a separate "needs review" list. If the analysis cannot tell where the job can be done, the posting always goes here.
- R9 How filters work: as a user I can open a page that explains how the app works out each fact (seniority, languages, relocation, etc.) from a posting, and what strict, weak and off mean for each filter.
- R10 Location filter: for each search I choose one or more countries, or one or more cities, or all the allowed countries (R4). Countries and cities are never mixed in the same search. See "Location filter: open points".
- R11 Freshness label: every posting shows when the app last checked that it is still on the company's job board, in days, never hours: a green "Checked today", or a warning like "Checked 3 days ago" when the sync of that company is failing. Why: old or closed postings are a real problem on other job sites, so freshness is a reason to use this app. "Checked", not "updated": the company did not change the posting.

## Filter logic
Every fact extracted from a posting has three states:
- YES: the posting states it (e.g. "0-2 years", "EU candidates welcome")
- NO: the posting states the opposite (e.g. "5+ years", "must live in NL")
- UNKNOWN: the posting does not say, or the extraction is not confident

Every filter has three modes:

| Mode   | YES  | NO       | UNKNOWN                               |
|--------|------|----------|---------------------------------------|
| Strict | pass | rejected | rejected (or moved to "needs review") |
| Weak   | pass | rejected | pass                                  |
| Off    | pass | pass     | pass                                  |

Seniority is not read only from the number of years: title and responsibilities count too (e.g. "lead the team", "design the architecture" = senior even without a number).

Every filter starts with a default mode set by the app, and the user can switch each filter to any of the three modes.

## Location filter: open points
To be decided before building R10:
- The same city can have different names (e.g. Munich / München).
- One posting can list several cities.
- A posting can be remote, or have no recognizable city. Already decided: if the location is unclear the posting is saved, the
  analysis looks for the place in the full text, and if it is still unclear the posting goes to "needs review" (R8).
- Lever also sends the country code and the work mode (remote, hybrid, onsite) as separate fields. Not saved for now.

## New only (R5): open point
To be decided before building R5: what "new" means. On Lever the published date can be years old for a
posting that is still open, probably because the ad is reused. The database already has both dates:
published_at (from the job board) and first_seen_at (when the app found it).
