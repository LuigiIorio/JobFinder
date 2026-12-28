-- "Fluency in French or Spanish": one of the two is enough. These languages are in required_languages too.
-- Empty: all the required languages are needed. No posting analyzed so far has a choice, so nothing to fill in.
ALTER TABLE analysis
    ADD COLUMN alternative_languages TEXT[] NOT NULL DEFAULT '{}';
