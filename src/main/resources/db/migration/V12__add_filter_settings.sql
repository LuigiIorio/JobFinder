-- The filters of the user. One row, because in v1 there is one user.
-- An empty value (no years, an empty list) means that the filter hides nothing.
CREATE TABLE filter_settings (
    id              INTEGER PRIMARY KEY CHECK (id = 1),
    countries       TEXT[] NOT NULL, -- ISO codes. Without countries and cities: all the allowed countries
    cities          TEXT[] NOT NULL, -- English names
    location_mode   TEXT NOT NULL CHECK (location_mode IN ('STRICT', 'WEAK')), -- the only filter that cannot be off
    min_years       INTEGER,
    max_years       INTEGER,
    years_mode      TEXT NOT NULL CHECK (years_mode IN ('STRICT', 'WEAK', 'OFF')),
    levels          TEXT[] NOT NULL, -- JUNIOR, MID, SENIOR. Used only for the ads that do not say the years
    level_mode      TEXT NOT NULL CHECK (level_mode IN ('STRICT', 'WEAK', 'OFF')),
    languages       TEXT[] NOT NULL, -- the languages the user speaks, English names
    languages_mode  TEXT NOT NULL CHECK (languages_mode IN ('STRICT', 'WEAK', 'OFF')),
    relocation_mode TEXT NOT NULL CHECK (relocation_mode IN ('STRICT', 'WEAK', 'OFF')),
    CHECK (countries = '{}' OR cities = '{}'), -- never mixed
    CHECK (min_years <= max_years)
);

INSERT INTO filter_settings
VALUES (1, '{}', '{}', 'STRICT', NULL, NULL, 'WEAK', '{}', 'WEAK', '{}', 'WEAK', 'OFF');
