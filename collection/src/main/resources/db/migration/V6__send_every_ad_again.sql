-- Once: the reading now keeps the work mode of the job board too, and the ads it already has are without. The text is the same, so
-- nothing is read again and nothing is paid.
UPDATE job_posting
SET changes_sent = 0;
