-- When the first sync of a company worked. The postings found by that sync are not new for real:
-- the company was just added to the list, and its postings may be years old. NULL means never synced
ALTER TABLE company
    ADD COLUMN first_synced_at TIMESTAMPTZ;

-- Companies already synced: the first sync is when their first postings were found. With no postings at all,
-- the last sync is good enough: everything found from now on comes after it
UPDATE company
SET first_synced_at = COALESCE((SELECT MIN(first_seen_at) FROM job_posting WHERE company_id = company.id), last_synced_at)
WHERE last_synced_at IS NOT NULL;
