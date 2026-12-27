-- Lever has its own field for remote, hybrid or in the office. It is used only when the text of the ad does not say it.
-- NULL: the company did not fill it in, or the job board does not have it (Greenhouse). The next sync fills it for the open postings.
ALTER TABLE job_posting
    ADD COLUMN board_work_mode TEXT CHECK (board_work_mode IN ('REMOTE', 'HYBRID', 'ONSITE'));
