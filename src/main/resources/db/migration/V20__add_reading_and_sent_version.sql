-- The collection remembers the last version of each posting it sent to the reading: what is different goes out.
-- NULL: never sent.
ALTER TABLE job_posting
    ADD COLUMN sent_version TEXT;

-- The list of the reading: its own copy of every ad it received, and what Claude found in it.
-- posting_id is only a number, not a link: one day the postings will be in another database.
CREATE TABLE reading (
    posting_id        BIGINT PRIMARY KEY,
    company           TEXT NOT NULL,
    title             TEXT NOT NULL,
    location          TEXT NOT NULL,
    description       TEXT NOT NULL,
    content_hash      TEXT NOT NULL,        -- the version of the text above
    published_at      TIMESTAMPTZ NOT NULL,
    open              BOOLEAN NOT NULL,
    status            TEXT NOT NULL CHECK (status IN ('WAITING', 'DONE', 'FAILED')),
    attempts          INTEGER NOT NULL,     -- failed attempts on this text
    error             TEXT,                 -- NULL unless the last attempt failed
    read_hash         TEXT,                 -- the version of the text the facts are about. NULL: never read
    facts             JSONB,
    model             TEXT,
    instructions_hash TEXT,
    read_at           TIMESTAMPTZ,
    results           INTEGER NOT NULL,     -- how many times something came out of a reading
    results_sent      INTEGER NOT NULL      -- the last of them that was sent
);

-- To copy the facts when the same text was already read
CREATE INDEX reading_read_hash ON reading (read_hash);

-- What was already read or tried: otherwise it would be read, and paid, again. The others arrive as messages.
INSERT INTO reading (posting_id, company, title, location, description, content_hash, published_at, open, status, attempts, error,
                     read_hash, facts, model, instructions_hash, read_at, results, results_sent)
SELECT p.id, c.name, p.title, p.location, p.description, p.content_hash, p.published_at, p.closed_at IS NULL,
       p.analysis_status, p.analysis_attempts, p.analysis_error,
       a.analyzed_content_hash,
       CASE WHEN a.id IS NOT NULL THEN jsonb_build_object(
               'softwareDeveloper', a.is_software_developer,
               'countries', to_jsonb(a.countries),
               'cities', to_jsonb(a.cities),
               'minYears', a.min_years,
               'seniority', a.seniority,
               'requiredLanguages', to_jsonb(a.required_languages),
               'residenceRequired', a.residence_required,
               'workMode', a.work_mode,
               'contractType', a.contract_type,
               'techStack', to_jsonb(a.tech_stack),
               'origins', (SELECT coalesce(jsonb_object_agg(o.fact, jsonb_build_object('source', o.source, 'evidence', o.evidence)), '{}'::jsonb)
                           FROM analysis_origin o WHERE o.analysis_id = a.id)) END,
       a.model, a.instructions_hash, a.analyzed_at, 0, 0
FROM job_posting p
         JOIN company c ON c.id = p.company_id
         LEFT JOIN analysis a ON a.job_posting_id = p.id
WHERE a.id IS NOT NULL
   OR p.analysis_status = 'FAILED'
   OR p.analysis_attempts > 0;

-- How the messages traveled until now (DeliverySwitch). One row.
CREATE TABLE delivery (
    way TEXT NOT NULL CHECK (way IN ('DIRECT', 'KAFKA'))
);
INSERT INTO delivery (way) VALUES ('DIRECT');
