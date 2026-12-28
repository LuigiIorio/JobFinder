-- What the app remembers about the sync of each company, to retry only the ones that failed
ALTER TABLE company
    ADD COLUMN last_synced_at  TIMESTAMPTZ,                -- NULL means never synced
    ADD COLUMN failing_since   TIMESTAMPTZ,                -- first failure after the last good sync, NULL means it works
    ADD COLUMN last_failed_at  TIMESTAMPTZ,
    ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0; -- on the day of last_failed_at
