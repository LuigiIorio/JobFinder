-- "Ukrainian/Russian": one of the two is enough. The app reads the slash since now, and only when a reading arrives: these ads were
-- already here with both languages needed. The choice is made of the required languages with nothing but a slash between them.
UPDATE analysis a
SET alternative_languages = choice.languages
FROM (
    SELECT an.id, array_agg(l.name ORDER BY l.n) AS languages
    FROM analysis an
    JOIN analysis_origin o ON o.analysis_id = an.id AND o.fact = 'LANGUAGES' AND o.source = 'STATED'
    CROSS JOIN LATERAL unnest(an.required_languages) WITH ORDINALITY AS l (name, n)
    WHERE o.evidence !~* '\y(both|beide|beides)\y'
      AND EXISTS (
        SELECT 1
        FROM unnest(an.required_languages) AS other
        WHERE other <> l.name
          AND (o.evidence ~* ('\y' || l.name || '\s*/\s*' || other || '\y') OR o.evidence ~* ('\y' || other || '\s*/\s*' || l.name || '\y')))
    GROUP BY an.id) AS choice
WHERE a.id = choice.id
  AND cardinality(a.alternative_languages) = 0;
