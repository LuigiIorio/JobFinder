# Domain model (v1)

The data is in three databases, one for each service ([why](07-services.md#decisions)). The same ad has the same number in all of them.

| Database | Entities |
|---|---|
| Collection | Company, JobPosting |
| Reading | Reading, AnalysisDay, ReadingBlock, ReadingBlockPosting, ModelComparison, QualityPosting, QualityReading, QualityJudgment |
| Site | its copy of Company and JobPosting, Analysis, ReadingStatus, Account, AccountIdentity, SavedJob, the sessions |

## Entities

### Company
id, name, ats_type (GREENHOUSE | LEVER | LEVER_EUROPE | ASHBY), board_slug, openings
first_synced_at, last_synced_at, failing_since, last_failed_at, failed_attempts, switched_off_at
openings: how many the job board had at the last sync, before leaving any out. Empty if never counted, and then the company is synced again.
The last six are the memory of the sync. first_synced_at tells which postings were already there when the company was added (R5). failing_since is empty while the sync works, and switched_off_at while the company is synced.
Unique: (ats_type, board_slug)
The company list lives only in the database. It is inserted by Flyway
migrations (V2, then a new migration for every change), never kept in app config. Every week GitHub proposes the next one
([how the companies are chosen](03-v1-scope.md#job-boards-and-companies-decisions-28-december-2026)).
A company with two job boards has two rows with the same name: for who uses the site it is one company.
The allowed values of ats_type are only in the code (AtsType). Why: a new job board is one new class, one new name and the companies, and nothing else changes.

### JobPosting
id, company_id, external_id, title, location, description, url,
content_hash, published_at, first_seen_at, last_seen_at, closed_at,
board_work_mode (REMOTE | HYBRID | ONSITE), changes, changes_sent
Unique: (company_id, external_id)
Only closed_at and board_work_mode can be empty: an empty closed_at means the posting is still open.
changes counts how many times there was something to tell the other services, and changes_sent is the last one that was sent: if they are different, the posting goes
([how](07-services.md#how-it-works)). Company has the same two columns.
The copy of the site has no external_id and has analysis_status (WAITING | DONE | FAILED), about the text it shows.
board_work_mode is a field of Lever (workplaceType). It is empty for Greenhouse, or if the company did not choose it.
location is the text written by the company. The sync uses it to drop the postings that are clearly elsewhere (see Rules).
The location filter (R10 in 02-requirements.md) uses countries and cities of the Analysis, which Claude takes from the whole ad.
published_at comes from first_published (Greenhouse) or createdAt (Lever).
createdAt can be years old (2019, 2020) for a posting that is still open: see R5 in 02-requirements.md.
Lever splits a posting in parts: description is all of them together (text, lists, closing text),
because the requirements are often in the lists. If a posting has several places, location has them all: "Paris; Lyon".

### Analysis (one per JobPosting)
id, job_posting_id, analyzed_content_hash, analyzed_at, model, instructions_hash, is_software_developer,
countries, cities, min_years, seniority (JUNIOR | MID | SENIOR), required_languages,
alternative_languages (the ones in required_languages of which one is enough),
residence_required, work_mode (REMOTE | HYBRID | ONSITE),
contract_type (PERMANENT | FIXED_TERM | FREELANCE | INTERNSHIP), tech_stack, programming_languages,
other_seniority (the second possible level, always next to the first one),
unclear (JSON: the facts on which the ad contradicts itself, each with its sides: answer, sentence, job page or text)
An empty value or an empty list means UNKNOWN.
Which facts: the ones the v1 filters and the card (R3) need. Agencies and on-call are not asked: their filters are
not planned. Accepted downside: to add a fact later, Claude has to read
all the open postings again, and it is paid again.
countries has ISO codes (DE, IT), plus EU when the job can be done from any allowed country (remote in the EU, in Europe, in the world).
cities, countries and languages have English names or codes. Claude does not always write a city in the same way, so the app recognises it again, in any language ([cities](09-cities.md)).
Years and level are two separate facts. min_years is a fact: always STATED, with the sentence copied from the ad, never worked out
from the level. The main filter is the range of years. seniority is always INFERRED: Claude works it out from responsibilities, years and
title together, and explains why. The title alone counts little, because the names of the internal levels mislead ("Engineer III" is often senior).
If the ad does not say the level and there are only the years: 0-2 is JUNIOR (so "2+ years" is junior), 3-5 is MID, more is SENIOR.
Managers who mainly lead people do not count as software developers. Since 29 December 2026 neither do the software architects who do not write code: they stay only if the ad says that they also write it.
A fact in unclear has no value and no origin ([what the visitor sees](02-requirements.md#the-ad-is-not-clear)). Only WORK_MODE, LANGUAGES and RESIDENCE can be there.
Each side needs its own sentence, and the app checks it like the others: it must be in the text, or be the work mode of the job page. With fewer than two different answers the reading is not good and is done again.
It is JSON because the filters run in Java on all the open ads, and nothing searches it in the database.
programming_languages: the programming languages the candidate must know, each with its years if the ad asks for them ("at least 3 years of Java" is Java, 3+ years),
and with the mark that one of them is enough ("Java or Kotlin", "we prefer Python, but Java is fine"). It is always STATED, like the years.
Not in it: the languages that are only a plus or only named, the ads that accept any similar language ("Java, Go or similar"), and what is not a programming
language (frameworks, databases, tools, and also SQL, HTML and CSS). In doubt it is empty. The version does not count: Java 21 is Java. The same language always has the same name ("Golang" is Go, "JS" and "Node.js" are JavaScript): the app does it, not Claude,
so it can be corrected without paying a new reading.
It is only a fact to show: no filter uses it, and no ad is hidden for it. So a wrong sentence here drops only this fact, while for the others it makes the whole answer
unusable. The checks with a second AI do not compare it. Why now: Claude reads all the ads once, and a fact added later would be paid twice.
It is saved as JSON, because nothing searches it. Accepted downside: one sentence only is kept, so if two languages are in two places of the ad only one is proved.

### AnalysisOrigin (one per known fact)
analysis_id, fact, source (STATED | INFERRED), evidence
Every fact has its origin: source and evidence, one short sentence. A fact without an origin is UNKNOWN.
The origins of work mode and contract type are saved, checked and shown like the others.
The tech stack has no origin: its names are copied from the ad, and a name that is not there is dropped.
They are saved in the order in which they first appear in the ad, because the card shows only the first 6 (R3).
Why a separate table: the values that the filters use stay simple columns, and the origins are only read to be shown.
STATED: evidence is the sentence copied from the posting. INFERRED: evidence is Claude's explanation.
Why: a copied sentence can be checked at a glance, and the app can check that it really is in the text.
An explanation is used only when there is nothing to copy.
Rejected: only the value (to check it, somebody has to read the whole ad again), only explanations
(they sound right even when they are wrong) and only sentences (seniority often comes from several parts of the text).
Check: for every STATED fact the app searches the copied sentence in the text of the posting. It is a plain text search
(spaces, upper/lower case and formatting do not count), with no second call to Claude. It proves that the sentence exists,
not that Claude understood it. An INFERRED fact cannot be checked by code, so the user sees it marked as inferred.
Rejected: trusting Claude with no check (a made-up sentence could reject a good posting and nobody would notice)
and only counting the missing sentences in the log (meanwhile the filters would use made-up facts).
If a sentence is not in the text, the whole analysis counts as a failed attempt and is not saved: the posting is analyzed
again, at most 3 times, then it is not shown (see the retry rules below). Each case is logged, to know how often it happens.
Why: what the app shows as a fact must be reliable, and a second reading often fixes it.
Rejected: keeping the fact marked as "not verified" (the filters would use it, and could reject a good posting unseen)
and turning only that fact into UNKNOWN (an ad that really asks for 5 years would look like one that does not say them).
Accepted downside: one wrong sentence makes the app pay for the whole reading again. To check again after the first real analyses.

### QualityPosting (the postings of the quality check)
id, job_posting_id, title, location, description, content_hash, added_at
A copy of the text of each posting, so the check stays the same when the company changes or closes the posting.
They are chosen by hand and added with SQL, only in my local database: the texts belong to the companies, so they do not go on GitHub.
My verdicts are in QualityJudgment.

### QualityReading (one per posting, model and version of the instructions)
id, quality_posting_id, model, instructions_hash, read_at, facts (JSON), problem, dollars
What Claude answered about the postings of the quality check. If the instructions or the model change, all the postings are read again:
otherwise the check would judge an old version of the app. That is why ModelComparison is not used here: it does not know the instructions.
Filled only by hand, on my PC (`http/quality.http`). The command asks for a maximum in dollars, and stops before it, not after.
It counts for the daily limit, like every paid answer.

### QualityJudgment (one per posting and fact)
id, quality_posting_id, fact, answer (list, empty = the ad does not say it), saw_claude, judged_at
What I say about the same posting. Unique: (quality_posting_id, fact), so an ad can be left halfway.
The facts are the ones the filters use: software developer, countries, cities, work mode, minimum years, level, languages, residence.
Not the contract and the technologies: they are only shown on the card, so a mistake there never hides a job.
I follow the same rules as Claude, word for word: the page takes them from its instructions and shows them next to every question.
Why: with different rules the two answers cannot be compared.
saw_claude is false for one ad in five, where Claude's answers are hidden: it tells if seeing them changes my answers.
Only on my PC: online the page does not exist (profile `online`).
How the two answers are compared: [the rules](03-v1-scope.md#quality-check-the-rules-28-december-2026).

### ModelComparison (one per posting and model)
id, job_posting_id, model, content_hash, read_at, facts (JSON), problem, tokens, dollars
Unique: (job_posting_id, model, content_hash)
What each model answered about the same posting, to choose the model. Filled only by POST /analysis/comparison, which has
the chosen models read the postings of the quality check.
Why a separate table: Analysis has one row per posting, so the second model would overwrite the first. A comparison never
changes the facts or the status of a posting, and an answer already saved is not paid again.
Every model gets one attempt: an answer that cannot be used is a result too (problem says why, facts is empty).

### AnalysisDay (one per day with at least one analysis)
day, paid_answers
How many answers of Claude were paid on that day, good or unusable. It is the memory of the daily limit.
Why in the database: a restart of the app must not give 50 more analyses.

### ReadingStatus (in the site, one per posting with an answer)
posting_id, content_hash, status
How the reading of an ad is, and for which version of its text. Why not in JobPosting: the answer can arrive before the ad, or before its new text, and it must not be lost.

### Reading (one per posting that arrived at the reading)
posting_id, company, title, location, description, content_hash, published_at, open, status (WAITING | DONE | FAILED), attempts, error,
read_hash, facts (JSON), model, instructions_hash, read_at, results, results_sent
The list of the postings to read, with its own copy of the text, and what Claude found. The reading uses only this table, never JobPosting or Analysis.
posting_id is only a number, not a link: the posting is in another database ([why](07-services.md#decisions)).
read_hash says which text the facts are about: different from content_hash, the new text is still to read. results and results_sent say if there is something to send to the site.
Why the text is copied: the reading cannot look into the database of the collection. Accepted downside: the same text is saved twice.

### ReadingBlock (one per block of postings that arrived together) and ReadingBlockPosting (one per posting of a block)
number, started_at, max_dollars, dollars, paid_answers, stopped, finished_at, checked_at, approved_at
block_number, job_posting_id, outcome (READ | FAILED | GONE, empty = still to read), sample_hash
How far the blocks of old postings are ([rules](#rules), "Old postings"). The list of the postings is decided when the block starts.
sample_hash says which text the other model reads: if the company changes the ad in the meantime, that ad is left out of the check.

### ReadingBatch (one per group of ads sent to Claude together) and ReadingBatchPosting (one per ad of a batch)
claude_id, purpose (BLOCK | AGAIN | NEW), block_number, started_at, finished_at, problem, dollars, tokens
batch_id, posting_id, content_hash, outcome (READ | FAILED | CHANGED | NO_ANSWER, empty = still to save)
What Claude is reading now, and what each batch cost ([rules](#rules), "Batches"). claude_id is the number that Claude gives: with it the answers can be collected after a restart.
Why in the database: a batch is paid when Claude reads it, not when we collect it. Without this row a restart would send, and pay, the same ads again.

### FilterSettings (one per visitor, in the browser or in the account)
where, countries, cities, levels, languages, work_modes, relocation
where: EVERYWHERE | COUNTRIES | CITIES. relocation: OPEN_TO_RELOCATION (the button "Relocation welcome") or none. NOT_ONLY_RESIDENTS is still accepted and means nothing. There are no modes and no years: one rule holds for all ([filter logic](02-requirements.md#filter-logic)).
Location (R10): either countries or cities has values, never both. A main city is saved with its name ("Berlin"), the others with their number of GeoNames ("3182351"). Both empty means all the allowed countries.
An empty value means that the filter hides nothing.
Without a login each browser keeps its own in a cookie, for a year, and sends them with every page it asks for.
After a login they are in Account.filters, as the same JSON ([rules](02-requirements.md#login-r17)).
A browser without filters sees every job, and so does one with a cookie that cannot be read.
The filters saved before 28 December 2026 are still read: the years are ignored, and a mode that was off means nothing chosen ([how the others change](02-requirements.md#filter-logic)).
Why: 03-v1-scope.md, "Online: decisions". The old table filter_settings (V12) is deleted by V13.

### Account
id, email, name, filters (JSON), created_at, last_seen_at
Unique: email (lower case, always verified by Google or GitHub).
filters is empty until they are chosen. last_seen_at is written once a day at most, so not every page writes in the database.

### AccountIdentity (one per way to log in)
id, account_id, provider (GOOGLE | GITHUB), subject
Unique: (provider, subject). subject is the number of the person on Google or GitHub: it never changes, while the email can.

### SavedJob (one per account and marked job)
id, account_id, job_posting_id, status (APPLIED | HIDDEN), saved_at
Unique: (account_id, job_posting_id), so a job has one state. Available is the third one: no row. No other states will come.
job_posting_id is only a number, without a foreign key: Account, AccountIdentity, SavedJob and the sessions belong to the site, and the ads
are only a copy, which comes from another service ([why](03-v1-scope.md#login-decisions-28-december-2026)). The site asks for titles and companies by number, in one place (PostingNames).

### ProblemReport (one for each "Feedback")
message, email (empty: no answer wanted), page (empty: not known), reported_at

It is not tied to an account: who reports a problem does not need one. After 12 months it is deleted (jobfinder.problem.months-kept).

### The visits (visit_day, visit_origin, visit_filter, visit_secret, visitor_today)
visit_day: day, visitors, pages, ads_opened, apply_clicks, apply_visitors, searches, searches_without_jobs. One row for each day (Berlin), kept forever: only numbers.
visit_origin: day, kind (SITE | COUNTRY), name, visitors. Who is not here came directly, or the browser did not say it.
visit_filter: day, kind, value, chosen, without_jobs. One row for each filter used in that day, like "levels, JUNIOR". A city has its name in full, "Milan, Italy", never its number.
visit_secret and visitor_today: only for the day that is going on, then deleted. The rules are in [Visits](#visits).

### UnknownCity (one per city that our list does not have)
name, found_at. So the email about a city goes out once, and not for every ad that names it ([cities](09-cities.md)).

### Sessions (spring_session, spring_session_attributes)
Tables of Spring Session. A session has the number of the account and nothing else about the person.
Before the login it lasts 10 minutes, and it has the job that waits to be marked. Who only reads the site has no session.

## Relations
Company 1 -> many JobPosting
JobPosting 1 -> 0..1 Analysis
Analysis 1 -> many AnalysisOrigin
Account 1 -> many AccountIdentity
Account 1 -> many SavedJob
JobPosting 1 -> many SavedJob, only by number

## Rules
- Who logs in: first the app looks for (provider, subject), then for the email. So a new email on Google does not lose the account, and an old
  address given to another person does not open it.
- What Google and GitHub say is used once: the app keeps number, email and name, and throws away the permission they gave.
- APPLIED means that the user clicked "Apply" and did not undo it. The app cannot know if the application was sent.
- Marking twice changes nothing and keeps the first date. Hidden never replaces Applied.
- Deleting an account deletes identities, marked jobs, filters and sessions at once. The backups keep them until they expire (7 days at most).
- Forgotten accounts: every night the ones not seen for 24 months are deleted (jobfinder.account.months-kept).
- Identity: a posting is the same if company and external_id match.
- Change: content_hash is computed from title, location and description.
  If it differs from analyzed_content_hash, analyze again.
- Closing: a posting missing from a successful fetch gets closed_at.
  A failed fetch closes nothing. Postings are never hard deleted.
- Failed company: if the fetch or the save of one company fails, nothing changes for
  that company, the error is logged and the sync goes on with the next one.
- Automatic sync: the collection starts every hour and syncs only the companies that are behind:
  not synced since the last scheduled time (07:00 or 19:00, Berlin) and with attempts left. This one rule
  covers the two daily syncs, the retries, and the catch-up when the app was off at that time.
- Retries: after 3 failures a company waits for the next scheduled time, then it is tried again.
  Why per company: one broken job board must not touch the others or be forgotten.
  Rejected: one global "sync done" date (failed companies stay old until the next day,
  and nobody notices) and never retrying again (a company would stay lost after it is fixed).
- Few requests: the job boards are downloaded at the same time, each one with 2 requests together and 4 a second at most (1 a second on Lever).
  "Too many requests" is not a failure of the company: the job board is left in peace for a minute, then the same company is tried again.
- Job board that is down: after 5 failures in a row its other companies are not tried, and they wait for the next start. They did not fail, so they keep their attempts.
  The other job boards go on. "Not found" does not count: the job board works, it is that company that is not there.
- Empty list: when a company that has open postings suddenly has no jobs at all, nothing is closed the first time. The company stays behind, so the next start (within an hour)
  asks again, and if the list is still empty the postings are closed. Why: a mistake of the job board took all the postings of a company off the site until the next good download.
  Accepted downside: when a company really closes everything, its postings stay up to one hour more. No new column: openings, which is 0 after the first time, is the memory.
  Rejected: waiting for the next scheduled time (12 hours with postings that can be closed).
- Broken company: after 7 days without its job board the company is switched off, because it closed the page or it moved to another system.
  Its open postings are closed, nobody downloads it any more, and there is no email: only a WARN log and the failing list.
  To switch it on again: a migration that empties switched_off_at and failing_since.
  Rejected: an ERROR every day, as before 28 December 2026 (with so many companies there would always be one, and the emails would not be read any more).
  Rejected: trying forever (an ad that nobody can check would stay open on the site).
  If more than one company out of 10 of the same job board fails, the problem is the job board: no company is switched off, and after one day an ERROR
  comes at each scheduled sync. Why: otherwise a change in the answers of Ashby would empty the site in a week, in silence.
  If the postings are downloaded but cannot be saved, the problem is ours: an ERROR after 3 days, and the company stays on.
- Failing list: GET /companies/failing shows every company with failing_since set, from the first
  failure, the oldest first. A company leaves the list as soon as its sync works again. The ones switched off stay there, with the date.
- The whole list as data (GET /jobs) was deleted on 29 December 2026. Why: the site does not use it, and people must use the site, not download the list.
  Rejected: behind the password (nobody would use it).
- An ad that closed after the last check: about 1 in 100 closes between two checks (20 out of 2,098, on 29 December 2026). So "Apply" goes through the site, that asks the
  job board at that moment (`OriginalAd`). If the ad is gone, a page says it. If the job board does not answer in 3 seconds, or says anything else, the visitor goes on to the ad.
  Why: "Checked today" must not end on a closed ad. Accepted downside: the click waits for a moment, and the site now calls the job boards, but only here: every page works without them.
  Rejected: more checks a day (it costs more, and some ads would still close in between).
  Some companies show their jobs only inside their own site (Helsing, FTMO, Lemonade): their page on Ashby does not exist, but the ad opens with another address, and "Apply" finds it.
- Ads that only collect CVs for the future ("Talent Network", "Open Application") are not jobs: they are never saved nor shown, and nobody pays to have them read (`NotOneJob`).
- The clicks of the same account on "Apply", "Hide" and "Undo" are saved one after the other: together, in a different order, they stopped each other.
- When the database is down the pages that need it fail at once, and only one request a second tries again (`DatabaseDown`). Why: if all of them waited, with many visitors also the pages
  without the database and the check of AWS would get no answer, and AWS would stop a healthy site. Accepted downside: a very short stop gives errors instead of a wait.
- A manual sync (the collection started with `jobfinder.sync.everything=true`) always syncs every company, and its failures count as attempts.
- One sync at a time: a second one waits for the first to finish. This holds for all the copies of the app, because the lock is in the
  database (PostgreSQL advisory lock): two copies have separate memories, but the same database.
  When the second copy gets its turn it looks again at which companies are behind, finds none, and downloads nothing.
  If a copy dies halfway, its connection to the database closes and the lock is free again: nobody has to unlock it by hand.
  Tried with two copies on the same database: only one did the sync, and when it was killed halfway the other one finished the work.
  Accepted downside: if only the connection breaks while the sync is running, another copy can start before the first has finished.
  Nothing is saved twice, because a posting is unique for company and external_id: the save of that company fails and is tried again.
  Another one: the lock keeps one database connection busy for the whole sync.
  Rejected: a "sync running" flag in a table (if the copy dies, the flag stays on and the syncs stop until somebody notices) and one
  special copy that does the syncs (two kinds of copies to run and to pay).
- Sync and analysis are two separate processes: the sync does its job even when Claude is down,
  and a failed analysis never counts as a failure of the company.
- When the analysis runs: only for new postings, once the old ones are read and the setting is on. 40 minutes after each download it sends, in one batch, the open postings
  that need it (never analyzed, or content changed). It does not know the downloads, only their times: the postings arrive as messages ([how](07-services.md#how-it-works)).
  Accepted downside: a new posting is on the site one or two hours after the download, not some minutes after.
  Rejected: analyzing during the sync (it mixes two processes, and a Claude outage would block new postings), and reading them one at a time every hour (twice the price).
- Batches: Claude reads many ads together at half price, and gives the answers back later: usually within an hour, in 24 hours at most.
  The blocks, the ads to read again and the new ads go this way. POST /analysis and the quality check still read one ad at a time.
  One batch at a time, and while it is out nothing else is read, so no ad can be paid twice.
  Before it leaves, the batch is written in the database. Every minute the reading asks if the answers are ready, and each one passes the same checks as an ad read alone.
  The facts, the cost and the end of an ad are saved together.

  | What happens | What the reading does |
  |---|---|
  | It restarts while a batch is out, or while it saves the answers | It goes on with the same batch, from the first answer not saved |
  | It stops after sending, before it knows the number of the batch | It looks for it at Claude, by time and size. If after 10 minutes it is not there, it never left: the ads go in a new one |
  | An ad expired, or Claude broke on it | It was not paid. It goes in the next batch |
  | The answer cannot be used | It counts as an attempt, like for an ad read alone |
  | The text of the ad changed in the meantime | The answer is thrown away (and paid), the new text goes in the next batch |
  | Two ads have the same text | Only one leaves, the other one copies its facts |

  The instructions are the same for all the ads, so Claude keeps them for one hour and we pay them almost nothing after the first time. A small request leaves them there before the batch.
  Accepted downside: the answers are not immediate. Nobody waits for them.
- Analysis retries, per posting: at most 3 attempts, one per batch. Then the app stops trying until the
  content changes, because the same text would almost always fail again and every attempt costs money.
  The verdict of that posting is NEEDS_REVIEW, and it is not shown. The reason is in the table of the reading (`Reading.error`).
  If Claude does not answer (down, no credit, no key), it does not count as an attempt: the posting did nothing wrong.
  The rule is simple: no answer does not count and costs nothing, an answer that cannot be used counts and is paid.
- Analysis circuit breaker: after 5 failures in a row the reading by hand stops. A block stops if more than 10% of the answers of a batch cannot be used, or if Claude reads none.
  In a row, not in total: 5 failures spread over 1,630 postings are normal, 5 in a row mean a general problem.
- Daily limit: Claude reads at most 150 postings a day (jobfinder.analysis.daily-limit), counting POST /analysis, the
  automatic analysis and the comparison of the models together (not the blocks). When the limit is reached the round stops, the other postings stay WAITING for the next day,
  and the log says how many they are. The newest postings are always read first.
  Why: the app spends real money, so a mistake (a bug, a wrong command) must never cost more than one day of limit.
  What counts: every answer that is paid, even if it cannot be used. No answer does not count, like for the attempts.
  A day goes from midnight to midnight, Berlin time.
  Why 150 (decision of 29 December 2026, it was 50): with the wider title filter about 45 new ads come on a working day, sometimes 70, and other sources will come. A day costs about 1.60 dollars
  at most in batches, about 15 dollars a month are expected. When thousands of ads arrive together they go in blocks, and I approve the maximum each time.
  Rejected: 300 a day and no blocks (nothing to approve, but a mistake could cost about 95 dollars a month) and staying at 50 (the ads already open would almost never be read).
  Raising it once: the parameter dailyLimit of POST /analysis changes the limit for that round only, by hand. The setting stays the same.
  Only on my PC: online the parameter is not accepted, and the limit changes only in the settings. Why: the command is on the internet,
  so even with the password it must not be able to spend more than one day of limit.
  A very long ad is cut at 60,000 characters, because the limit counts the ads and not their length.
  The blocks do not count here: they have limits of their own (next rule).
- Blocks, for many postings that arrive together (jobfinder.analysis.blocks): first a few, then all the others. The old postings had 3: 50, 100, and all the others together with the ones to read again.
  The ones that the wider title filter let in have 3: 50, another 50 because the instructions changed after the first ones, and all the others that are waiting. The ones already read are not in them, also if the instructions have changed. Only an ad whose text was changed by the company waits again and is paid again, as always. A block starts only by my command,
  after the previous one was read, checked and approved. Until the last one is approved, the automatic analysis reads nothing, even if it is on.
  Why: a mistake in the instructions is found after 50 postings, not after 1,500.
  Limits of a block: a fixed list of postings, and a maximum in dollars. Before it is read, each ad counts as 0.02 dollars: a batch leaves only with the ads there is room for,
  so the maximum is never passed. When the answers are back and cost less, the others leave in a second batch. If the ads of a batch cost more than 0.02 dollars each, the block stops.

  | Block | Postings | Expected | Maximum |
  |---|---|---|---|
  | 1 | 50, one at a time | cost 1.14 dollars | 1.50 dollars |
  | 2 | 100 | cost 1.12 dollars | 2 dollars |
  | 3 | the others, 2,727 with the ones to read again | cost 28.34 dollars | 37.50 dollars |
  | 4 | 50 of the wider title filter | about 0.55 dollars | 1 dollar |
  | 5 | 50, with the instructions of 30 December 2026 | about 0.55 dollars | 1 dollar |
  | 6 | the others, about 1,700 | about 18 dollars | 23 dollars |

  Block 4 starts only after the first download that follows the update (07:00 or 19:00, Berlin time). Before it only about 265 ads saved long ago are waiting: the trial would check
  the wrong ones, and if the last block started then too, the other 1,500 would come at 150 a day.
  The last block starts only if the check of the trial before it finds no mistake. The app does not decide it: it asks for a complete check, and who approves must look at the mistakes. In the meantime the new ads of the day wait too, and they go in the last block if they arrive before it starts.

  An ad cost 0.0228 dollars in block 1 and about 0.0104 in the last one, in a batch (28 December 2026). All the blocks were read that evening: 2,867 ads, 10 failed, 30.60 dollars.
  The 10 failed because Claude also gave the code of Kosovo (XK), which is not in the list of country codes of the app.
  Since then a country code that the app does not know is left out and the rest of the answer stays. If no country is left, the place is unknown.
  The other model checked 50 ads of each block. Real mistakes of the app: 0, 1 and 2. The three are about the place, when the location field and the text do not agree.
  Cause: the instructions say to trust the more precise of the two, so a city that is only in the field can be lost. Now the code corrects it ("Known mistakes", below).
  The 10 get one more try with a command (POST /analysis/blocks/failed, at most 0.20 dollars each time). Only one: if it fails again the app stops again.
  There were 4 blocks: with the first one checked and half the price, the one of 200 was joined to the last one.

  Rejected: raising the daily limit during the blocks (one more setting to put back, and it would hold for every other command too).
  Nobody can go beyond the maximum of a block without an approval, and the credit on the Claude account is always the last limit.
  If a block stops halfway (maximum reached, no credit), the same command goes on from there and pays nothing twice. After a restart it goes on by itself.
- Known mistakes: what Claude gets wrong in the same way more than once is corrected by the code (`Corrections`), after every answer. A check on 100 ads (29 December 2026) found 7 wrong, and these are the causes.
  - Place: if the location field and the text say different places, both are kept. The job page of Doctolib says Paris and the text Levallois: who looks for Paris must find it.
    Until 29 December 2026 the text won when it had a line "Location: Vienna".
    Not when the text says plainly where the job is ("relocation to Budapest", "this role is based in our Zurich office", "hire someone in Italy"): then only what the same sentence names is added. "Move to New Zealand" at Propellerhead
    is published in Munich, because the company looks for people there. The first run on the site would have added a wrong place to 11 ads of 45, and it was stopped before saving.
    Accepted downside: if the text says it in other words, or in another language, the ad shows both places.
    A city with the same name as one of ours stays where Claude found it: "CA - Valencia" is in California. The sentence of Claude stays as the reason, so running the correction again changes nothing.
    A line that starts with "Based in Bordeaux" says it plainly too, and so does "a full-time position based in Copenhagen" (30 December 2026).
    A city is found wherever it is in the field ("Switzerland (Lausanne)"). "Madrid (remote)" adds Spain and not the city. "Remote (Germany)" is not "anywhere in the EU" when the sentence of Claude does not speak
    of Europe or of the world.
  - Must already live there: only if the ad says it. "Remote within Poland" does not: who moves there can do the job. Claude guessed it in 11 ads, and 10 were wrong, all with that reason. So a guess is never kept.
  - Open to relocation: only if the ad offers help or a visa for this job, welcomes who comes from abroad, or the job can be done from anywhere in Europe (30 December 2026).
    That a job is open in three countries does not say it: Claude guessed it in 4 ads of 100, all wrong. Neither does help that perhaps is not for this job: "for certain roles we can help with relocation".
    So the code takes away a guess when no sentence of the ad welcomes who moves or says "anywhere in the EU", and an answer that stands only on a "perhaps". The ad then says nothing about it.
    Accepted downside: an ad that says it in words the code does not know loses "Open to relocation", and stays in the list as an ad that does not say it.
    The site shows "Relocation welcome" for fewer ads than these: only when the sentence talks about moving there or about a visa ([rule](02-requirements.md#relocation)).
  - Programming languages: ".NET" is C# and "Node.js" is JavaScript, because an ad that asks for "Java, Kotlin or .NET" seemed to ask for none.
  - Languages: in "Norwegian and/or English" Claude gave only English. The other one is added when the sentence has a choice between two languages and is not about a plus or a team.
    A "/" is a choice too ("Ukrainian/Russian"), but not in "bilingual French/English". A comma before it is not: in "English, Ukrainian/Russian" English is needed.
  - The language of the ad: an ad in French that asks only for English had only English, because Claude lists what the ad asks for. The code adds French (`AdLanguage`, 30 December 2026).
    It was so in 8 of the 2,459 ads online, all in French, and in about 1 of 20 ads of Teamtailor and Personio, also in German and Spanish. All the 8 were read one by one, and no other ad changes.
    The language is found by its small words, and must clearly win against ten others: "du" and "et" are Danish too, so without the comparison a Danish ad seemed French.
    Tried on 45,145 ads of the companies, in about 30 languages, against a language library: no ad was given a wrong language, and about 7% of the ones in French, German and Spanish were not recognized. Those stay as they are.
    Not when English is only estimated. Not when the ad speaks of its own language ("Deutsch von Vorteil"), or says which language they speak in the company, or is written in English too.
    Accepted downside: "français" about something else ("un acteur français") is enough to leave the ad as it is.
    Rejected: the same for the ads in English that ask only for German. Who reads them knows English.
  - Two levels in the title: for "Mid/Senior Backend Engineer" Claude chose one, and who looks for the other did not find the job. The code adds the other one (6 ads of 30 December 2026).
    Rejected: "Senior" in the title is always Senior. Claude chose a lower level in 19 other ads with that word, and its reasons are good: "you do not need to be a senior engineer", 1-4 years, or who learns from the seniors.

  The ads already read are corrected with a command, for free: GET /analysis/blocks/corrections shows what would change, POST saves it and sends it to the site.
  Rejected: only changing the instructions (all the ads would have to be read again, about 30 dollars, and Claude could still make the mistake).
- Trial of the new instructions (29 December 2026): 200 ads never used before, from 200 companies and 15 countries, read by separate assistants that did not know the answers of the app.
  Wrong facts: about 14 ads of 200 before (7%), 4 of 200 with the new instructions (2%). Then the causes of these 4 were corrected, and the same 200 gave none: on ads already used to correct, so 2% is the honest number.
  The causes: architects, a job page that says something else than the text, "remote within the country" read as "already living there", a second office lost.
  Both sides were read by sessions of Claude Code and not with the API, so the first ads read online are checked again in the same way.
- Three rounds on the instructions (30 December 2026), with 100 new ads each: 7 wrong, then 3, then 4 ([how, and what it does not prove](08-measurements.md#three-rounds-of-100-ads-30-december-2026)).
  Rejected: rules for rare cases. Four were written and taken away: a "Senior" with 2-5 years (it corrected one ad and made two others doubtful), an ad open to all the levels,
  years that the ad calls "indicative", a language named once as a choice and once as needed.
  Known and left: there is one choice of programming languages for each ad, so "Java or Python, and also JavaScript or TypeScript" and "at least two of these four" are not shown well. It was so in 3 ads of 300.
- Check of a block: another model reads up to 50 postings of the block, chosen at random, without the answers of the app, and with the same rules.
  It is a session of Claude Code that reads files and writes files, so it costs nothing on the API. The app refuses the check of its own model.
  Then the app compares the answers, with the same facts as the quality check, and the report shows only the postings where the two do not agree,
  with both answers and the sentence of the ad. I decide who is right. The level is only for information.
  The app checks the sentences of the other model too: if one is not in the ad, or an answer is missing, the check is not finished and the block cannot be approved.
  Not decided yet: how to read a block again if it goes badly. For now everything stops there. When the instructions change, the command of
  "Changed instructions" (below) reads again all the jobs read with the older ones, not only one block.
- Sync and analysis do not wait for each other: a posting can change while Claude is reading it. The answer is saved as the one of the old text, and the new
  text stays WAITING. The lock in the database is only for two syncs, and another one for two rounds of reading.
- On its own or by command: the automatic analysis is off since 1 January 2027 (jobfinder.analysis.automatic). Nothing calls Claude by itself,
  only a command does. A block or a batch that a command started goes on by itself until it ends, also after a restart.
  Why: I decide when money is spent. Accepted downside: new ads reach the site only after a command, so the list gets older until then.
  Before: on in the settings since 29 December 2026. From that evening it waited again, because new blocks were added and they were not all approved.
  POST /analysis still reads a few postings by hand and says how much it cost. GET /analyses shows the facts found.
- Work mode, the text weighs more: Claude also gets the field of the job board (`<work_mode>`, since 30 December 2026), because only who reads both can see if they contradict each other.
  If the text explains it, the text wins. If they really say two different things, the ad is not clear. If only the job page says it, Claude gives nothing and the site uses the field, for the card and for the filters on the city and the work mode.
  Why: in up to 51 of the 161 Lever ads the text does not say it (27 December 2026). It costs nothing: it arrives with the same download,
  and it is not part of content_hash: if only the field changes, Claude does not read the ad again. Accepted downside: a doubt that starts or ends with that change is seen at the next change of the text.
  The first time, the collection sends all its ads once more, so the reading knows the field of the ads it already has. Nothing is read again for this.
- Left out on purpose: what Stripe and Elastic write only on their own site (days in the office, salary), because it needs special code for each company, that breaks when
  the site changes, and the work mode on Greenhouse (21 ads), because every company has its own field. Accepted downside: about 10 Stripe jobs possible from home do not say it here.
- Identical text: if the same model, with the same instructions, has already read a posting with the same content_hash, its facts are copied. Claude is not called,
  so it costs nothing and does not count for the daily limit. Why: the same text must not be paid twice, or get two different answers.
  The work mode of the job board must be the same too, because Claude reads it.
  content_hash includes the place, so it does not help with the same job in several countries: today it saves 2 readings of 1,630.
- Changed instructions: each analysis remembers which version of the instructions it was read with (instructions_hash, empty = older than 28 December 2026).
  When they change, one command reads again the open postings read with older ones. Nothing starts on its own, because it costs money.
  It can read only the doubtful ones, where the older instructions were wrong most often: the work mode is not the one of the job page, or the job is for an architect.
  Why: they are about 120 of 2,900 (29 December 2026), and the other known mistakes are corrected by the code.
  Until the new answer is good, the site shows the old one. One command sends one batch, with the ads that 15 dollars are surely enough for (750), and the next one goes on with what is left.
  Until 30 December 2026 it was 2.60 dollars (130 ads): reading again all the 2,900 would take 22 commands instead of 4.
  Like the blocks, it does not count for the daily limit.
  Rejected: putting them back among the waiting ones (they would disappear until the new answer, and an answer that cannot be used would lose good facts).
- Trial (27 December 2026): one round by hand on 100 postings (about 1.70 dollars), to build the results page and the filters on real data.
  They are the newest ones with a clear developer title (clearTitles=true), in the allowed countries. Why the stricter titles: the
  title filter of the sync was wide on purpose until 28 December 2026, and only 37 of the 100 newest postings are clearly developer jobs.
  Accepted downside: with the automatic analysis off, a trial posting whose text changes keeps its warning (R13) until it is read by hand.
- Analysis status: WAITING means Claude has not read the current text yet, it is only a matter of time.
  FAILED means something is broken: 3 attempts failed, and analysis_error says why. DONE means the facts are saved.
  They are never mixed, otherwise a real problem would be hidden among postings that are just waiting.
- A posting waiting for its first analysis is not shown. How many are waiting is not on the site (R12).
  Why: without the analysis the filters cannot work, and the app is useless without its filters.
  Rejected: showing it in the normal list without a verdict (the user would see postings that do not match
  the filters, like on other job sites) and NEEDS_REVIEW (it mixes waiting with broken).
  Accepted downside: if Claude is down, the new postings cannot be seen until it is back.
- An analyzed posting whose text changes goes back to WAITING, with its attempts at zero, and keeps its old analysis
  until the new one is ready. It stays visible with the old verdict and a warning (R13).
  Why: seeing for a while a posting that may no longer match is better than losing one that may still match,
  and the original ad is one click away (R7). The filters still work, on the facts of the previous text.
  Rejected: hiding it (a posting disappears even for a comma, and for a whole evening if Claude is down),
  the old verdict without a warning (the user knows nothing about the change) and moving it to
  NEEDS_REVIEW (it mixes waiting with postings that cannot be judged).
  If the new analysis fails 3 times, the posting is NEEDS_REVIEW like the others.
- Reopening: if a closed posting comes back, closed_at is cleared.
- Verdict: PASS | FAIL | NEEDS_REVIEW is not stored.
  It is computed on each search from Analysis and FilterSettings.
  Rules that hold for every search, already in the code: a job that is not for a software developer, or only outside the allowed
  countries, is FAIL and is not shown. If the role or the place is unknown, or the analysis failed, it is NEEDS_REVIEW.
  Then the filters, one by one: each says YES, NO, UNKNOWN (the ad does not say it) or NOT USED. One NO is enough for FAIL.
  Without a NO, one UNKNOWN is enough to leave the ad out. These jobs are counted above the list, and the visitor can add them at the end.
- Posting page (R14): /postings/{id}. It shows the text of the ad after removing everything that is not plain text formatting
  (scripts, images, forms), because it is HTML written by somebody else.
- Results page (https://jobfinderfordevs.com, localhost:8080 only in development): one card for each PASS, the newest first (what "new" means: R5 in 02-requirements.md). A fact that the ad does not say is
  not on the card, and "Not stated" on the posting page. NEEDS_REVIEW postings are not shown (R8).
- Same job in several countries: one card, with one row for each ad (R20 in 02-requirements.md). Until 28 December 2026 every ad had its own card.
  Measured on the 1,630 open postings: 141 jobs are repeated (same company, same title), with 269 more cards than jobs.
  Rejected: the same company and title only. It mixes different jobs: 20 of the 141 groups have texts that are mostly different.
  Rejected: only identical texts. They are almost never identical, because each country has its own salary: it would remove 53 cards of 269.
  Chosen: the same company and title, and at least half of the technologies in common. Checked by hand on the 95 ads online: 70 cards, and no
  different jobs together. The ads are put together when the page is made, so nothing is saved.
- Same job on two job boards: it is there once. If two ads of the same job, from two job boards of the same company, are for the same places, only one is shown:
  the one that the user marked, or the oldest one. So a job hidden on one job board does not come back from the other.
- Freshness label (R11): it is a warning when the last sync of the company failed, or when the last scheduled one is missing
  for more than an hour (until then the sync may still be running). "Checked today" is never a warning: if the morning worked and the evening did not, today the ad was still there.
- No fake values: a required field is never filled with a placeholder
  (e.g. "unknown" location). If required data is missing, the posting is not saved.
- Invalid posting: it is skipped with a WARN log (company, external_id, reason).
  The other postings of the same fetch are still saved.
  If the posting was already saved, it keeps its last valid data and stays open:
  it is still on the job board, so it is not closed.
- Sync summary: each sync logs, per company, how many postings were downloaded, and how many of them were
  saved, updated, closed, skipped (missing data), filtered (not a developer role) and outside (a visa is needed).
  The saved postings that did not change are only in the downloaded ones.
  The last line is the total: "Sync finished: 107905 postings downloaded from 2080 companies before any filter". It is the number for
  the README. The companies that failed are not in it. The hourly retries log only the companies they
  sync again, so the number to use is the one of a line with all the companies.
- Developer roles only: a posting whose title is not a developer job is not saved ([what is in and what is out](03-v1-scope.md#title-filter-decisions-28-december-2026)).
  The filter looks at the word that says the job ("engineer", "developer") and at the words before it, the nearest first: "Software Support Engineer" is support,
  "Machine Learning Software Engineer" is software. If nothing says which engineer it is, it looks at the rest of the title: "Senior Engineer" passes, "Senior Engineer, Data" does not.
  A word that it does not know is out for an engineer ("Payroll Engineer") and in for a developer ("Salesforce Developer"). Then the analysis checks the role on the full text.
  The titles left out are not in the log any more, only how many they are: they are more than 100,000 at every sync.
  If a saved posting changes its title and is not a developer job any more, it is closed. If the title is the same and it was the filter that changed, it stays:
  it can be already read. The reading leaves out of its queue the ones that it has never read.
- Allowed countries only: the EU, Norway, Iceland, Liechtenstein and Switzerland, where an EU citizen
  needs no visa. A posting that is clearly elsewhere ("London", "Remote (UK)", "Remote US") is not saved,
  only counted in the log. With several places ("London or Berlin") one allowed place is enough.
  An unclear location ("Remote", "EMEA", an unknown town) passes, and the analysis decides on the full text.
  Lever also sends the country code of the first place. It decides only when there is one place and its text does not tell
  where it is: "Remote" with GB is dropped, "Remote - Europe" with US passes. Greenhouse sends no code.
  If the analysis finds that a posting is outside the allowed countries, the log says its original location
  ("outside the allowed countries"), so I can add that place to the ones to drop. Known so far: Worksop (UK).
  If the analysis cannot tell either, the verdict is NEEDS_REVIEW, whatever the filters are.
  If a saved posting moves to a place that is not allowed, it is closed.

## Visits
How many people use the site. The numbers must be true. They are at `/visits`, with the password of the administrator.
- A small script (seen.js) says that a page was opened, that an ad was opened next to the list, that a filter was changed, or that "Apply" was
  clicked. Health checks, the warm-up and most bots only download the page, so they are not counted. The bots that run the script are left out by their name.
  Accepted downside: who blocks scripts is not counted. Counting the downloads on the server would count many hidden bots as people.
- A visitor of a day is a code: HMAC of the address and the browser, with a random secret of that day. The address is never saved or logged.
  The secret is in the database, so two copies of the site make the same code. Up to 10 minutes after the end of the day the secret and the codes are deleted.
  The safety copies of the database keep them for 7 days at most, and the privacy page says it.
- Two days cannot be compared, so 7 and 30 days are "the sum of the daily visitors", never "unique users of the month".
- Not perfect in a day either: two people with the same network and browser are one visitor, a person with a phone and a computer is two.
- The site and the country of a visitor are the ones of the first page of the day: after a login the site before would be Google or GitHub.
  The country comes from the time zone of the browser (time-zone-countries.properties): free, and without the address. The apps of the phones often do not say the site.
- A search is a list that a visitor asked for by changing a filter. A filter is "chosen" when it was not there before the change, so who refines the same
  search does not count the first filter again. It finds nothing if the visitor sees "No jobs with these filters today", or the same for the chosen cities.
  With "Last 24 hours" or "Last 7 days" an empty list is not counted as empty: it only says that nothing is new.
  Not counted as searches: the filters that arrive with a link, the ones saved from the last time, and the pages like /jobs/berlin.
- Each filter is counted on its own. Which ones were together is not saved, and neither is who chose them. On a day with one visitor all the totals are about
  that person, so the privacy page says that who did what is not saved, not that the totals say nothing. Accepted downside: an empty search for "Berlin, junior" counts for both, and the numbers do not say that it was the pair.
- Who clicks "Apply" more than once in a day is one visitor. The mark is next to the code of that day, and goes away with it.
- Who comes back is known only for the accounts: last_seen_at after created_at. It moves only 24 hours after the visit before, so who comes back
  only sooner is not counted. Rejected for the others: a number in the browser of each visitor, or the
  same secret for more days. Both recognize a person.
- The page answers first, the visit is counted after, one at a time. If the database does not answer or more than 1,000 wait, some visits are lost and the site goes on.
- One visitor counts at most 1,000 times in a day, against programs that try to make the numbers grow.
- My visits: opening `/visits` writes a note in that browser (localStorage), and from then on it is not counted.
- The browser inside the app of Claude is not counted either: Claude uses it to try the site. It was counted until 29 December 2026.
