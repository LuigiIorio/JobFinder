-- The job boards are listed in the code (AtsType): a new one must not need a change here too.
ALTER TABLE company DROP CONSTRAINT company_ats_type_check;

-- A company whose job board is not there any more is not synced: the collection says since when. NULL: it is synced
ALTER TABLE company ADD COLUMN switched_off_at TIMESTAMPTZ;
