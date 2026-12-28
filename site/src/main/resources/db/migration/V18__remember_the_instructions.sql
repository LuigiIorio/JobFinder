-- Which version of the instructions for Claude an ad was read with: when they change, the ads can be read again.
-- NULL: read before the app wrote it down, so with older instructions.
ALTER TABLE analysis
    ADD COLUMN instructions_hash TEXT;
