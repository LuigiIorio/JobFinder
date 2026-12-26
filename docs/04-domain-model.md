# Domain model (v1)

## Entities

### Company
id, name, ats_type (GREENHOUSE | LEVER), board_slug
Unique: (ats_type, board_slug)

### JobPosting
id, company_id, external_id, title, location, description, url,
content_hash, published_at, first_seen_at, last_seen_at, closed_at
Unique: (company_id, external_id)

### Analysis (one per JobPosting)
id, job_posting_id, analyzed_content_hash, is_software_developer,
min_years, seniority (JUNIOR | MID | SENIOR), required_languages,
residence_required, work_mode, contract_type, tech_stack
A missing or uncertain value means UNKNOWN.

### FilterSettings (single row in v1)
location, max_years, max_years_mode, accepted_languages,
languages_mode, relocation_mode
Modes: STRICT | WEAK | OFF

### UserAction
id, job_posting_id, type (APPLIED | HIDDEN), created_at

## Relations
Company 1 -> many JobPosting
JobPosting 1 -> 0..1 Analysis
JobPosting 1 -> many UserAction

## Rules
- Identity: a posting is the same if company and external_id match.
- Change: if content_hash differs from analyzed_content_hash, analyze again.
- Closing: a posting missing from a successful fetch gets closed_at.
  A failed fetch closes nothing. Postings are never hard deleted.
- Reopening: if a closed posting comes back, closed_at is cleared.
- Verdict: PASS | FAIL | NEEDS_REVIEW is not stored.
  It is computed on each search from Analysis and FilterSettings.