-- What the company chose in the form of its job board, NULL if there is nothing. Claude reads it next to the text, to say when the two
-- do not agree. The ads already here get it with the next message of the collection, which sends all of them again (its V6).
ALTER TABLE reading
    ADD COLUMN board_work_mode TEXT CHECK (board_work_mode IN ('REMOTE', 'HYBRID', 'ONSITE'));
