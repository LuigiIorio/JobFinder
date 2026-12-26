# Domain model (v1)

## Entities

### Company
id, name, ats_type (GREENHOUSE | LEVER), board_slug,
last_synced_at, failing_since, last_failed_at, failed_attempts
The last four are the memory of the sync. failing_since is empty while the sync works.
Unique: (ats_type, board_slug)
The company list lives only in the database. It is inserted by Flyway
migrations (V2, then a new migration for every change), never kept in app config.

### JobPosting
id, company_id, external_id, title, location, description, url,
content_hash, published_at, first_seen_at, last_seen_at, closed_at
Unique: (company_id, external_id)
Only closed_at can be empty: an empty closed_at means the posting is still open.
location is the text written by the company. How to get countries and cities
from it is still open: see R10 in 02-requirements.md.
published_at comes from first_published (Greenhouse) or createdAt (Lever).
createdAt can be years old (2019, 2020) for a posting that is still open: see R5 in 02-requirements.md.
Lever splits a posting in parts: description is all of them together (text, lists, closing text),
because the requirements are often in the lists. If a posting has several places, location has them all: "Paris; Lyon".

### Analysis (one per JobPosting)
id, job_posting_id, analyzed_content_hash, is_software_developer,
min_years, seniority (JUNIOR | MID | SENIOR), required_languages,
residence_required, work_mode, contract_type, tech_stack
A missing or uncertain value means UNKNOWN.

### FilterSettings (single row in v1)
countries, cities, max_years, max_years_mode, accepted_languages,
languages_mode, relocation_mode
Modes: STRICT | WEAK | OFF
Location (R10): either countries or cities has values, never both. Both empty means all the allowed countries.

### UserAction
id, job_posting_id, type (APPLIED | HIDDEN), created_at

## Relations
Company 1 -> many JobPosting
JobPosting 1 -> 0..1 Analysis
JobPosting 1 -> many UserAction

## Rules
- Identity: a posting is the same if company and external_id match.
- Change: content_hash is computed from title, location and description.
  If it differs from analyzed_content_hash, analyze again.
- Closing: a posting missing from a successful fetch gets closed_at.
  A failed fetch closes nothing. Postings are never hard deleted.
- Failed company: if the fetch or the save of one company fails, nothing changes for
  that company, the error is logged and the sync goes on with the next one.
- Automatic sync: at startup and every hour the app syncs only the companies that are behind:
  not synced since the last 06:00 (Berlin) and with attempts left. This one rule covers
  the daily sync, the retries, and the catch-up when the app was off at 06:00.
- Retries: after 3 failures a company waits for the next 06:00, then it is tried again.
  Why per company: one broken job board must not touch the others or be forgotten.
  Rejected: one global "sync done" date (failed companies stay old until the next day,
  and nobody notices) and never retrying again (a company would stay lost after it is fixed).
- Broken company: after 3 days of failures the sync logs an ERROR, because the job board has
  probably moved and must be fixed by hand. The app keeps trying every day.
  Still open: whether to stop trying after many days.
- Failing list: GET /companies/failing shows every company with failing_since set, from the first
  failure, the oldest first. A company leaves the list as soon as its sync works again.
- Open postings: GET /jobs reads only the database (closed_at empty), newest first. It never calls
  the job boards, so it works and stays fast even when one of them is down.
- A manual sync (POST /sync) always syncs every company, and its failures count as attempts.
- One sync at a time: a second one waits for the first to finish.
- Reopening: if a closed posting comes back, closed_at is cleared.
- Verdict: PASS | FAIL | NEEDS_REVIEW is not stored.
  It is computed on each search from Analysis and FilterSettings.
- No fake values: a required field is never filled with a placeholder
  (e.g. "unknown" location). If required data is missing, the posting is not saved.
- Invalid posting: it is skipped with a WARN log (company, external_id, reason).
  The other postings of the same fetch are still saved.
  If the posting was already saved, it keeps its last valid data and stays open:
  it is still on the job board, so it is not closed.
- Sync summary: each sync logs, per company, how many postings were
  saved, updated, closed, skipped (missing data), filtered (not a developer role) and outside (a visa is needed).
- Developer roles only: a posting whose title does not look like a developer role
  is not saved, and its title is logged. The filter is wide: when in doubt the
  posting passes, and the analysis decides on the full text.
  This includes "Business Developer" (sales) and hardware, mechanical or electrical engineers: they are saved,
  and the analysis discards them. A few useless analyses cost less than losing a mixed role
  like "Hardware/Software Engineer".
  Data scientists do not count as developers.
  If a saved posting stops looking like a developer role, it is closed.
- Allowed countries only: the EU, Norway, Iceland, Liechtenstein and Switzerland, where an EU citizen
  needs no visa. A posting that is clearly elsewhere ("London", "Remote (UK)", "Remote US") is not saved,
  and its title and location are logged. With several places ("London or Berlin") one allowed place is enough.
  An unclear location ("Remote", "EMEA", an unknown town) passes, and the analysis decides on the full text.
  If the analysis cannot tell either, the verdict is NEEDS_REVIEW, whatever the filter modes are.
  If a saved posting moves to a place that is not allowed, it is closed.
