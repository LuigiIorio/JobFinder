-- How many openings the job board of the company had at the last sync, before leaving any out: the home page says how many
-- the app goes through. NULL: never counted. The companies synced before this column are synced once more, only to count
ALTER TABLE company
    ADD COLUMN openings INTEGER;
