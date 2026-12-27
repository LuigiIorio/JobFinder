# Requirements (v1)

## User stories
- R1 Filters: as a user I set filters (location, seniority/max years of experience, required languages, relocation/residence). Each filter has a mode (strict, weak, off) that decides which postings I see: see "Filter logic". Filters for agencies, freelance and on-call come after v1 (03-v1-scope.md).
- R2 Preferences: as a user I set preferences (tech stack, e.g. Java; hybrid/remote; product company). They never hide postings, they only affect the order. How the order works is to be defined.
- R3 Quick summary: for every posting I see a short card with years required, languages, tech stack, work mode, relocation/residence, contract type, and the verdict with its reason.
- R4 One place: I search all the allowed countries in one place, software developer roles only. Allowed countries: where an EU citizen needs no visa (the EU, Norway, Iceland, Liechtenstein, Switzerland). Not the UK. The only mandatory filter is location.
- R5 New only: I can see only the postings that are new in the last 24 hours or 7 days. What "new" means: see "New only (R5)".
- R6 Applied/hidden: I can mark a posting as applied or hide it, so it never comes back.
- R7 Original link: every posting links to the original ad on the company's careers site.
- R8 Needs review: postings with missing information can be shown in a separate "needs review" list. If the analysis cannot tell where the job can be done, the posting always goes here. A posting whose analysis failed 3 times goes here too, so it does not disappear. Each posting says why it is here: which information is missing, or that the analysis failed.
- R9 How filters work: as a user I can open a page that explains how the app works out each fact (seniority, languages, relocation, etc.) from a posting, and what strict, weak and off mean for each filter.
- R10 Location filter: for each search I choose one or more countries, or one or more cities, or all the allowed countries (R4). Countries and cities are never mixed in the same search. See "Location filter: open points".
- R11 Freshness label: every posting shows when the app last checked that it is still on the company's job board, in days, never hours ("Checked today", "Checked 3 days ago"). It is green when the last scheduled sync of that company (07:00 or 19:00) worked, and a warning when it did not. So before 07:00 "Checked yesterday" is still green: nothing is late. Why: old or closed postings are a real problem on other job sites, so freshness is a reason to use this app. "Checked", not "updated": the company did not change the posting.
- R12 Waiting postings: a new posting is not shown until it is analyzed, because the filters cannot work without the analysis. The page says how many are waiting (e.g. "23 postings waiting for analysis").
- R13 Changed postings: when the text of an analyzed posting changes, the posting stays visible with its old verdict and a warning ("The text of this ad has changed, and the new one is not analyzed yet") until it is analyzed again. The user can check the original ad with one click (R7).
- R14 Posting page: when I click a posting, the first thing I see is a table with one row per filter: what I asked for, what the posting says, and where that comes from (see "Where a fact comes from"). So I understand at once why the posting matched. If the posting does not say it and the filter is weak, the row says so. The text of the ad comes after the table. The list keeps only the short card (R3), without sentences or explanations.

## Filter logic
Every fact extracted from a posting has three states:
- YES: the posting states it (e.g. "0-2 years", "EU candidates welcome")
- NO: the posting states the opposite (e.g. "5+ years", "must live in NL")
- UNKNOWN: the posting does not say, or the extraction is not confident

### Where a fact comes from
Every fact is shown with its origin, always one short sentence:
- Stated: the posting says it. The app shows the sentence copied from the ad (e.g. 2 years: "2+ years of experience with Java"), after checking that it really is there.
- Inferred: the posting does not say it directly. The app shows Claude's explanation (e.g. senior: leads the team and designs the architecture), marked as inferred, because it can be wrong.
- Not stated: UNKNOWN, with no sentence and no explanation.

### Filter modes
Every filter has three modes:

| Mode   | YES  | NO       | UNKNOWN                               |
|--------|------|----------|---------------------------------------|
| Strict | pass | rejected | rejected (or moved to "needs review") |
| Weak   | pass | rejected | pass                                  |
| Off    | pass | pass     | pass                                  |

Years and level are two separate facts:
- Years: a fact, shown with the sentence copied from the ad. The main filter is "max years". If the ad gives no number, the years are UNKNOWN.
- Level (junior, mid, senior): always inferred by Claude from responsibilities, years and title together, and shown with its explanation. "Lead the team" or "design the architecture" means senior even without a number. The title alone counts little, because the names of the internal levels mislead ("Engineer III" is often senior). If the ad does not say the level and there are only the years: 0-2 is junior (so "2+ years" is junior), 3-5 is mid, more is senior.
- To be decided in the Filters step: whether the level is also a filter, next to "max years". It matters for ads without a number.
  To consider: the level is inferred, so it can hide a good ad (example in 05-tech-stack.md, "Decision: Opus 5.6").
  In the trial the same ad was read as MID and as SENIOR, while the years never changed. But only 48 ads of 100 give the years.


Rejected postings are not shown at all: the app never shows a posting to say "this is not for you because...". The reason of a verdict (R3) is for the postings I do see.

Every filter starts with a default mode set by the app, and the user can switch each filter to any of the three modes.

## Location filter: open points
To be decided before building R10:
- The same city can have different names (e.g. Munich / München). Decided: the analysis saves the English name, so the filter compares only that.
- One posting can list several cities. Decided: the analysis saves all of them. Still open: how the filter treats them.
- A posting can be remote, or have no recognizable city. Already decided: if the location is unclear the posting is saved, the
  analysis looks for the place in the full text, and if it is still unclear the posting goes to "needs review" (R8).
- Lever also sends the country code and the work mode (remote, hybrid, onsite) as separate fields. The country code is used
  to filter the places during the sync (rule in 04-domain-model.md), but it is not saved. The work mode is not used for now.

## New only (R5)
Decided: "new" means found recently by the app (first_seen_at), in the last 24 hours or 7 days.
Why: 274 open postings have a published date of more than a year ago, because companies reuse old ads. With the published date
those jobs would never look new, and I would lose them.
Exception: for a company just added to the list the published date counts. Its first sync finds all its postings on the same day,
so otherwise they would all look new.
Rejected: the published date for everybody (it loses the reused ads).
The card shows the published date, and also the day the app found the job when that is the date that counts.
