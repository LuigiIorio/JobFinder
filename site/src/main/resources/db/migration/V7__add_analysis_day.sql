-- How many answers of Claude were paid on each day (Berlin time), good or unusable.
-- Saved here and not in memory, so the daily limit still holds after a restart.
CREATE TABLE analysis_day (
    day          DATE PRIMARY KEY,
    paid_answers INTEGER NOT NULL
);
