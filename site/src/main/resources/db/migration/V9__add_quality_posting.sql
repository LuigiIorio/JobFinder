-- The postings of the quality check: the verdicts of the user will be compared with the ones of the app.
-- Each one keeps a copy of its text, so the check stays the same when the company changes or closes the posting.
CREATE TABLE quality_posting (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_posting_id BIGINT NOT NULL UNIQUE REFERENCES job_posting (id),
    title          TEXT NOT NULL,
    location       TEXT NOT NULL,
    description    TEXT NOT NULL,
    content_hash   TEXT NOT NULL,          -- of the copied text
    added_at       TIMESTAMPTZ NOT NULL
);
