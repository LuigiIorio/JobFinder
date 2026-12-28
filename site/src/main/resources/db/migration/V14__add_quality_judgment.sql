-- What Claude answered about the postings of the quality check, with the instructions of that moment.
-- Separate from model_comparison: there the instructions do not count, here new instructions mean a new reading.
CREATE TABLE quality_reading (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    quality_posting_id BIGINT NOT NULL REFERENCES quality_posting (id),
    model              TEXT NOT NULL,
    instructions_hash  TEXT NOT NULL,          -- which version of the instructions Claude followed
    read_at            TIMESTAMPTZ NOT NULL,
    facts              JSONB,                  -- NULL when the answer cannot be used
    problem            TEXT,                   -- why the answer cannot be used
    dollars            NUMERIC(10, 6) NOT NULL,
    UNIQUE (quality_posting_id, model, instructions_hash),
    CHECK ((facts IS NULL) <> (problem IS NULL))
);

-- What I say about the same postings: one row for each fact, so an ad can be left halfway.
CREATE TABLE quality_judgment (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    quality_posting_id BIGINT NOT NULL REFERENCES quality_posting (id),
    fact               TEXT NOT NULL CHECK (fact IN ('SOFTWARE_DEVELOPER', 'COUNTRIES', 'CITIES', 'WORK_MODE', 'MIN_YEARS',
                                                     'SENIORITY', 'LANGUAGES', 'RESIDENCE')),
    answer             TEXT[] NOT NULL,        -- empty: the ad does not say it
    saw_claude         BOOLEAN NOT NULL,       -- false: I answered without seeing what Claude said
    judged_at          TIMESTAMPTZ NOT NULL,
    UNIQUE (quality_posting_id, fact)
);
