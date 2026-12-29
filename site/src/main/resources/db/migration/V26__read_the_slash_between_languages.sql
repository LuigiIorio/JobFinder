-- "Ukrainian/Russian": one of the two is enough. The app reads the slash since now, and only when a reading arrives: these ads were
-- already here with both languages needed. The choice is made of the required languages with nothing but a slash between them.
UPDATE analysis a
SET alternative_languages = choice.languages
FROM (
    SELECT an.id, array_agg(l.name ORDER BY l.n) AS languages
    FROM analysis an
    JOIN analysis_origin o ON o.analysis_id = an.id AND o.fact = 'LANGUAGES' AND o.source = 'STATED'
    CROSS JOIN LATERAL (
        -- With a \ before every sign: a name goes into a regular expression
        SELECT u.name, u.n, regexp_replace(u.name, '([^[:alnum:][:space:]])', '\\\1', 'g') AS pattern
        FROM unnest(an.required_languages) WITH ORDINALITY AS u (name, n)) AS l
    WHERE o.evidence !~* '\y(both(?!\s+(in\s+)?(writ|spoken|speak|verbal|oral|read))|each|beides?|jeweils|bilingual|zweisprachig|bilingue)'
      AND EXISTS (
        SELECT 1
        FROM unnest(an.required_languages) AS u (name)
        CROSS JOIN LATERAL regexp_replace(u.name, '([^[:alnum:][:space:]])', '\\\1', 'g') AS other
        WHERE u.name <> l.name
          AND (o.evidence ~* ('\y' || l.pattern || '\s*/\s*' || other || '\y') OR o.evidence ~* ('\y' || other || '\s*/\s*' || l.pattern || '\y')))
    GROUP BY an.id) AS choice
WHERE a.id = choice.id
  AND cardinality(a.alternative_languages) = 0;
