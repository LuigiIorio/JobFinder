-- The old postings are read in a few big blocks, each one started by hand after the previous one was checked.
CREATE TABLE reading_block (
    number       INTEGER PRIMARY KEY,
    started_at   TIMESTAMPTZ NOT NULL,
    max_dollars  NUMERIC(10, 6) NOT NULL,
    dollars      NUMERIC(10, 6) NOT NULL,
    paid_answers INTEGER NOT NULL,          -- not in analysis_day: a block has its own limits
    stopped      TEXT,                      -- why it ended early. NULL while it is running, and when it is finished
    finished_at  TIMESTAMPTZ,               -- every posting was tried
    checked_at   TIMESTAMPTZ,               -- another model answered about the whole sample, and the answers were compared
    approved_at  TIMESTAMPTZ                -- I say that it went well: the next block can start
);

-- Which postings are in a block. A posting whose answer could not be used can be in the next block too.
CREATE TABLE reading_block_posting (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    block_number   INTEGER NOT NULL REFERENCES reading_block (number),
    job_posting_id BIGINT NOT NULL REFERENCES job_posting (id),
    outcome        TEXT CHECK (outcome IN ('READ', 'FAILED', 'GONE')),  -- NULL: still to read
    sample_hash    TEXT,                    -- which text the other model reads. NULL: not in the sample
    UNIQUE (block_number, job_posting_id)
);
