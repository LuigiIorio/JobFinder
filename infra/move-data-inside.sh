#!/bin/bash
# Moves the data of the old app to the databases of the collection and of the reading. Run by move-data.sh, next to the databases.
# SITE, COLLECTION and READING say how to connect to each one. The database of the site is only read, never changed.
# Each new database gets everything or nothing, and one that already has ads is refused: so a second run cannot do damage.
set -euo pipefail
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
# run SITE: enters the database written in $SITE, with the password in $SITE_PASSWORD (on my PC it is not needed)
run() { local password="${1}_PASSWORD"; PGPASSWORD="${!password:-}" psql "${!1}" --no-psqlrc --quiet --tuples-only --no-align -v ON_ERROR_STOP=1; }

# All the files show the same moment, also if the site is on
run SITE <<'SQL'
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
\copy (SELECT id, name, ats_type, board_slug, first_synced_at, last_synced_at, failing_since, last_failed_at, failed_attempts, openings, 1, 0 FROM company WHERE board_slug IS NOT NULL) TO 'company'
\copy (SELECT id, company_id, external_id, title, location, description, url, content_hash, published_at, first_seen_at, last_seen_at, closed_at, board_work_mode, 1, 0 FROM job_posting WHERE external_id IS NOT NULL) TO 'job_posting'
-- What was already read or tried: otherwise it would be read, and paid, again. The other ads arrive as messages.
-- Also the ones of the quality check, whose page needs the name of the company
COPY (
    SELECT p.id, c.name, p.title, p.location, p.description, p.content_hash, p.url, p.published_at, p.closed_at IS NULL,
           p.analysis_status, p.analysis_attempts, p.analysis_error, a.analyzed_content_hash,
           CASE WHEN a.id IS NOT NULL THEN jsonb_build_object(
                   'softwareDeveloper', a.is_software_developer, 'countries', a.countries, 'cities', a.cities, 'minYears', a.min_years,
                   'seniority', a.seniority, 'requiredLanguages', a.required_languages, 'residenceRequired', a.residence_required,
                   'workMode', a.work_mode, 'contractType', a.contract_type, 'techStack', a.tech_stack,
                   'origins', (SELECT coalesce(jsonb_object_agg(o.fact, jsonb_build_object('source', o.source, 'evidence', o.evidence)), '{}')
                               FROM analysis_origin o WHERE o.analysis_id = a.id)) END,
           a.model, a.instructions_hash, a.analyzed_at, 1, 0
    FROM job_posting p
             JOIN company c ON c.id = p.company_id
             LEFT JOIN analysis a ON a.job_posting_id = p.id
    WHERE p.external_id IS NOT NULL
      AND (a.id IS NOT NULL OR p.analysis_status <> 'WAITING' OR p.analysis_attempts > 0
           OR EXISTS (SELECT FROM quality_posting q WHERE q.job_posting_id = p.id))
) TO STDOUT \g reading
\copy (SELECT day, paid_answers FROM analysis_day) TO 'analysis_day'
\copy (SELECT number, started_at, max_dollars, dollars, paid_answers, stopped, finished_at, checked_at, approved_at FROM reading_block) TO 'reading_block'
\copy (SELECT id, block_number, job_posting_id, outcome, sample_hash FROM reading_block_posting) TO 'reading_block_posting'
\copy (SELECT id, job_posting_id, model, content_hash, read_at, facts, problem, input_tokens, cache_write_tokens, cache_read_tokens, output_tokens, dollars FROM model_comparison) TO 'model_comparison'
\copy (SELECT id, job_posting_id, title, location, description, content_hash, added_at FROM quality_posting) TO 'quality_posting'
\copy (SELECT id, quality_posting_id, model, instructions_hash, read_at, facts, problem, dollars FROM quality_reading) TO 'quality_reading'
\copy (SELECT id, quality_posting_id, fact, answer, saw_claude, judged_at FROM quality_judgment) TO 'quality_judgment'
COMMIT;
SQL

# The numbers stay the same everywhere: the marks of the users (Applied, Hidden) and the links to the ads point to them.
# The companies written by the migration give way to the real ones
run COLLECTION <<'SQL'
BEGIN;
LOCK TABLE company, job_posting;
DO $$ BEGIN IF EXISTS (SELECT FROM job_posting) THEN RAISE 'The collection already has ads: nothing was moved'; END IF; END $$;
DELETE FROM company;
\copy company (id, name, ats_type, board_slug, first_synced_at, last_synced_at, failing_since, last_failed_at, failed_attempts, openings, changes, changes_sent) FROM 'company'
\copy job_posting (id, company_id, external_id, title, location, description, url, content_hash, published_at, first_seen_at, last_seen_at, closed_at, board_work_mode, changes, changes_sent) FROM 'job_posting'
SELECT setval(pg_get_serial_sequence('company', 'id'), max(id)) FROM company \g /dev/null
SELECT setval(pg_get_serial_sequence('job_posting', 'id'), max(id)) FROM job_posting \g /dev/null
COMMIT;
SQL

run READING <<'SQL'
BEGIN;
LOCK TABLE reading;
DO $$ BEGIN IF EXISTS (SELECT FROM reading) THEN RAISE 'The reading already has ads: nothing was moved'; END IF; END $$;
\copy reading (posting_id, company, title, location, description, content_hash, url, published_at, open, status, attempts, error, read_hash, facts, model, instructions_hash, read_at, results, results_sent) FROM 'reading'
\copy analysis_day (day, paid_answers) FROM 'analysis_day'
\copy reading_block (number, started_at, max_dollars, dollars, paid_answers, stopped, finished_at, checked_at, approved_at) FROM 'reading_block'
\copy reading_block_posting (id, block_number, job_posting_id, outcome, sample_hash) FROM 'reading_block_posting'
\copy model_comparison (id, job_posting_id, model, content_hash, read_at, facts, problem, input_tokens, cache_write_tokens, cache_read_tokens, output_tokens, dollars) FROM 'model_comparison'
\copy quality_posting (id, job_posting_id, title, location, description, content_hash, added_at) FROM 'quality_posting'
\copy quality_reading (id, quality_posting_id, model, instructions_hash, read_at, facts, problem, dollars) FROM 'quality_reading'
\copy quality_judgment (id, quality_posting_id, fact, answer, saw_claude, judged_at) FROM 'quality_judgment'
SELECT setval(pg_get_serial_sequence('reading_block_posting', 'id'), max(id)) FROM reading_block_posting \g /dev/null
SELECT setval(pg_get_serial_sequence('model_comparison', 'id'), max(id)) FROM model_comparison \g /dev/null
SELECT setval(pg_get_serial_sequence('quality_posting', 'id'), max(id)) FROM quality_posting \g /dev/null
SELECT setval(pg_get_serial_sequence('quality_reading', 'id'), max(id)) FROM quality_reading \g /dev/null
SELECT setval(pg_get_serial_sequence('quality_judgment', 'id'), max(id)) FROM quality_judgment \g /dev/null
COMMIT;
SQL

# What arrived, counted again in the new databases
lines() { wc -l < "$1" | tr -d ' '; }
moved() { echo "SELECT count(*) FROM $2" | run "$1"; }
for table in company job_posting; do
  [ "$(moved COLLECTION $table)" = "$(lines $table)" ] || { echo "$table: some rows are missing" >&2; exit 1; }
done
for table in reading analysis_day reading_block reading_block_posting model_comparison quality_posting quality_reading quality_judgment; do
  [ "$(moved READING $table)" = "$(lines $table)" ] || { echo "$table: some rows are missing" >&2; exit 1; }
done
echo "Moved: $(lines company) companies, $(lines job_posting) ads, $(lines reading) of them already read or tried"
