-- What the visitors look for, and how many of them click on "Apply". Only numbers for each day, like the others (V25).
-- The days before this change stay at zero: they were not counted.
ALTER TABLE visit_day ADD COLUMN apply_visitors        INTEGER NOT NULL DEFAULT 0;  -- different ones in this day
ALTER TABLE visit_day ADD COLUMN searches              INTEGER NOT NULL DEFAULT 0;  -- lists asked for by changing a filter
ALTER TABLE visit_day ADD COLUMN searches_without_jobs INTEGER NOT NULL DEFAULT 0;

-- Each filter on its own: which ones were chosen together is not saved.
CREATE TABLE visit_filter (
    day          DATE NOT NULL REFERENCES visit_day (day),
    kind         TEXT NOT NULL,            -- as in the address of the list: levels
    value        TEXT NOT NULL,            -- JUNIOR. A city has its name in full, "Milan, Italy", also when the address has a number
    chosen       INTEGER NOT NULL,         -- how many times
    without_jobs INTEGER NOT NULL,         -- how many searches with this filter found nothing
    PRIMARY KEY (day, kind, value)
);

-- Only for the day that is going on, then deleted with the rest of the row: who clicks twice is one visitor.
ALTER TABLE visitor_today ADD COLUMN applied BOOLEAN NOT NULL DEFAULT FALSE;
