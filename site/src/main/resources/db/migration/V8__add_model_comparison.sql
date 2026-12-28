-- What each model answered about the same posting, to choose the model to use.
-- Separate from analysis: a comparison never changes the facts or the status of a posting.
CREATE TABLE model_comparison (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_posting_id BIGINT NOT NULL REFERENCES job_posting (id),
    model          TEXT NOT NULL,
    content_hash   TEXT NOT NULL,          -- which version of the text was read
    read_at        TIMESTAMPTZ NOT NULL,
    facts          JSONB,                  -- NULL when the answer cannot be used
    problem        TEXT,                   -- why the answer cannot be used
    input_tokens       BIGINT NOT NULL,
    cache_write_tokens BIGINT NOT NULL,
    cache_read_tokens  BIGINT NOT NULL,
    output_tokens      BIGINT NOT NULL,
    dollars        NUMERIC(10, 6) NOT NULL,
    UNIQUE (job_posting_id, model, content_hash),
    CHECK ((facts IS NULL) <> (problem IS NULL))
);
