-- The programming languages the candidate must know: [{"name": "Java", "minYears": 3, "oneIsEnough": false}].
-- JSON and not simple columns, because they are only shown: no filter searches them. Empty: the ad asks for none, or it was read before.
ALTER TABLE analysis
    ADD COLUMN programming_languages JSONB NOT NULL DEFAULT '[]';

ALTER TABLE analysis_origin
    DROP CONSTRAINT analysis_origin_fact_check;
ALTER TABLE analysis_origin
    ADD CONSTRAINT analysis_origin_fact_check CHECK (fact IN ('SOFTWARE_DEVELOPER', 'PLACE', 'MIN_YEARS', 'SENIORITY', 'LANGUAGES',
        'RESIDENCE', 'WORK_MODE', 'CONTRACT_TYPE', 'PROGRAMMING_LANGUAGES'));
