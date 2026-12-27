-- WAITING: Claude has not read the current text yet. FAILED: 3 attempts failed, analysis_error says why.
ALTER TABLE job_posting
    ADD COLUMN analysis_status   TEXT NOT NULL DEFAULT 'WAITING'
        CHECK (analysis_status IN ('WAITING', 'DONE', 'FAILED')),
    ADD COLUMN analysis_attempts INTEGER NOT NULL DEFAULT 0, -- failed attempts on the current text
    ADD COLUMN analysis_error    TEXT;                       -- NULL unless the last attempt failed

-- The facts Claude found in a posting. NULL or an empty list means UNKNOWN.
CREATE TABLE analysis (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_posting_id        BIGINT NOT NULL UNIQUE REFERENCES job_posting (id),
    analyzed_content_hash TEXT NOT NULL,        -- which version of the text Claude read
    analyzed_at           TIMESTAMPTZ NOT NULL,
    model                 TEXT NOT NULL,
    is_software_developer BOOLEAN,
    countries             TEXT[] NOT NULL,      -- ISO codes (DE, IT), or EU when any allowed country is fine
    cities                TEXT[] NOT NULL,      -- English names (Munich, not München)
    min_years             INTEGER,
    seniority             TEXT CHECK (seniority IN ('JUNIOR', 'MID', 'SENIOR')),
    required_languages    TEXT[] NOT NULL,      -- English names (German, not Deutsch)
    residence_required    BOOLEAN,              -- must the candidate already live there?
    work_mode             TEXT CHECK (work_mode IN ('REMOTE', 'HYBRID', 'ONSITE')),
    contract_type         TEXT CHECK (contract_type IN ('PERMANENT', 'FIXED_TERM', 'FREELANCE', 'INTERNSHIP')),
    tech_stack            TEXT[] NOT NULL
);

-- Where each fact comes from. A fact without a row here is UNKNOWN: the posting does not say it.
CREATE TABLE analysis_origin (
    analysis_id BIGINT NOT NULL REFERENCES analysis (id),
    fact        TEXT NOT NULL CHECK (fact IN ('SOFTWARE_DEVELOPER', 'PLACE', 'MIN_YEARS', 'SENIORITY', 'LANGUAGES',
                                              'RESIDENCE', 'WORK_MODE', 'CONTRACT_TYPE')),
    source      TEXT NOT NULL CHECK (source IN ('STATED', 'INFERRED')),
    evidence    TEXT NOT NULL,                  -- STATED: sentence copied from the ad. INFERRED: Claude's explanation
    PRIMARY KEY (analysis_id, fact)
);
