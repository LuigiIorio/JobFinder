-- The cities that an ad names and our list does not have. The first time an email tells it, and only then: many ads can name the same one.
CREATE TABLE unknown_city (
    name TEXT PRIMARY KEY,
    found_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
