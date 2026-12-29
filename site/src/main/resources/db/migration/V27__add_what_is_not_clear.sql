-- When the ad contradicts itself there is no value, and here is what it says on each side: {"WORK_MODE": [{"says": ["HYBRID"], ...}, ...]}.
-- As JSON, because nothing searches it: the filters read all the open ads anyway.
ALTER TABLE analysis
    ADD COLUMN unclear JSONB NOT NULL DEFAULT '{}',
    -- the other possible level, next to the first one. NULL: the level is clear
    ADD COLUMN other_seniority TEXT CHECK (other_seniority IN ('JUNIOR', 'MID', 'SENIOR'));
