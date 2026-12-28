-- Who logs in with Google or GitHub. Only what the site needs: no password, no photo.
CREATE TABLE account (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email        TEXT NOT NULL UNIQUE,      -- lower case, already verified by Google or GitHub
    name         TEXT NOT NULL,
    filters      TEXT,                      -- the same JSON that a browser without a login keeps. NULL: never chosen
    created_at   TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL       -- 24 months after this day the account is deleted
);
CREATE INDEX account_last_seen_at ON account (last_seen_at);

-- How an account logs in: one row for Google, one for GitHub. The number never changes, the email can.
CREATE TABLE account_identity (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    provider   TEXT NOT NULL CHECK (provider IN ('GOOGLE', 'GITHUB')),
    subject    TEXT NOT NULL,               -- the number of the person there
    UNIQUE (provider, subject)
);
CREATE INDEX account_identity_account_id ON account_identity (account_id);

-- The jobs marked by a user: one state for each job.
CREATE TABLE saved_job (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id     BIGINT NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    job_posting_id BIGINT NOT NULL,         -- only the number, no foreign key: one day the ads will be in another database
    status         TEXT NOT NULL CHECK (status IN ('APPLIED', 'HIDDEN')),
    saved_at       TIMESTAMPTZ NOT NULL,
    UNIQUE (account_id, job_posting_id)
);

-- Who is logged in. These two tables belong to Spring Session, and their columns are its own.
CREATE TABLE spring_session (
    primary_id            CHAR(36) NOT NULL PRIMARY KEY,
    session_id            CHAR(36) NOT NULL,
    creation_time         BIGINT NOT NULL,
    last_access_time      BIGINT NOT NULL,
    max_inactive_interval INT NOT NULL,
    expiry_time           BIGINT NOT NULL,
    principal_name        VARCHAR(100)      -- the id of the account
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id CHAR(36) NOT NULL REFERENCES spring_session (primary_id) ON DELETE CASCADE,
    attribute_name     VARCHAR(200) NOT NULL,
    attribute_bytes    BYTEA NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);
