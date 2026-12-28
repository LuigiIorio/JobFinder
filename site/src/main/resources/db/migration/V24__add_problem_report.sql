-- What a visitor writes in "Report a problem". It is not tied to an account, and the address of the computer is never saved.
CREATE TABLE problem_report (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    message     TEXT NOT NULL,
    email       TEXT,                      -- NULL: no answer wanted
    page        TEXT,                      -- where the visitor was, like /postings/1075. NULL: the browser did not say it
    reported_at TIMESTAMPTZ NOT NULL       -- 12 months after this day it is deleted
);
CREATE INDEX problem_report_reported_at ON problem_report (reported_at);
