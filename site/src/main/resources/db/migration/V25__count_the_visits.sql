-- How many people use the site. What stays is only a number for each day: nothing here is about one person.
CREATE TABLE visit_day (
    day          DATE PRIMARY KEY,         -- in Berlin
    visitors     INTEGER NOT NULL,         -- different ones in this day. Two days cannot be compared: who comes back is counted again
    pages        INTEGER NOT NULL,
    ads_opened   INTEGER NOT NULL,
    apply_clicks INTEGER NOT NULL
);

-- Where the visitors of a day come from. Who is not here came directly, or the browser did not say it.
CREATE TABLE visit_origin (
    day      DATE NOT NULL REFERENCES visit_day (day),
    kind     TEXT NOT NULL CHECK (kind IN ('SITE', 'COUNTRY')),
    name     TEXT NOT NULL,                -- linkedin.com, or DE
    visitors INTEGER NOT NULL,
    PRIMARY KEY (day, kind, name)
);

-- Only for the day that is going on, then deleted: they tell if a visitor was already here today.
CREATE TABLE visit_secret (
    day    DATE PRIMARY KEY,
    secret BYTEA NOT NULL                  -- random, the same for all the copies of the site
);
CREATE TABLE visitor_today (
    day    DATE NOT NULL,
    code   BYTEA NOT NULL,                 -- made with the secret from the address and the browser, which are not saved
    events INTEGER NOT NULL,
    PRIMARY KEY (day, code)
);
