CREATE TABLE company (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       TEXT NOT NULL,
    ats_type   TEXT NOT NULL CHECK (ats_type IN ('GREENHOUSE', 'LEVER')),
    board_slug TEXT NOT NULL,
    UNIQUE (ats_type, board_slug)
);

CREATE TABLE job_posting (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id    BIGINT NOT NULL REFERENCES company (id),
    external_id   TEXT NOT NULL,
    title         TEXT NOT NULL,
    location      TEXT NOT NULL,
    description   TEXT NOT NULL,
    url           TEXT NOT NULL,
    content_hash  TEXT NOT NULL,
    published_at  TIMESTAMPTZ NOT NULL,
    first_seen_at TIMESTAMPTZ NOT NULL,
    last_seen_at  TIMESTAMPTZ NOT NULL,
    closed_at     TIMESTAMPTZ, -- NULL means the posting is still open
    UNIQUE (company_id, external_id)
);
