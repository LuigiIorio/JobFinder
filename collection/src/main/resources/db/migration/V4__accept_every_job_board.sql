-- The job boards are listed in the code (AtsType): a new one must not need a change here too.
ALTER TABLE company DROP CONSTRAINT company_ats_type_check;

-- A company that closed its job board, or changed system, is switched off on its own after some days. NULL: it is synced
ALTER TABLE company ADD COLUMN switched_off_at TIMESTAMPTZ;

-- ResearchGate left Lever: its board answers "not found" (28 December 2026)
UPDATE company SET switched_off_at = now(), failing_since = coalesce(failing_since, now()), changes = changes + 1 WHERE ats_type = 'LEVER' AND board_slug = 'researchgate';
UPDATE job_posting SET closed_at = now(), changes = changes + 1
WHERE closed_at IS NULL AND company_id = (SELECT id FROM company WHERE ats_type = 'LEVER' AND board_slug = 'researchgate');
