-- The card shows the first technologies of the ad, so the analyses already saved get the same order as the new ones:
-- where each name first appears as a whole word (Java is not JavaScript), then the names that are not found.
UPDATE analysis a
SET tech_stack = ARRAY(
        SELECT t.name
        FROM unnest(a.tech_stack) WITH ORDINALITY AS t (name, n)
        ORDER BY nullif(regexp_instr(
                         p.title || E'\n' || p.location || E'\n' || replace(p.description, '&amp;', '&'),
                         '(?<![[:alnum:]])' || regexp_replace(t.name, '([^[:alnum:][:space:]])', '\\\1', 'g')
                             || '(?![[:alnum:]+#])'), 0) NULLS LAST,
                 t.n)
FROM job_posting p
WHERE p.id = a.job_posting_id;
