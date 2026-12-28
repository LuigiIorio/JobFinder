package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** What was already read, and paid, before V20 must be in the list of the reading with its facts: otherwise it is paid again. */
class ReadingMigrationTest {

    @Test
    void whatWasAlreadyReadOrTriedIsInTheList() {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7")) {
            postgres.start();
            DriverManagerDataSource dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                    postgres.getPassword());
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            Flyway.configure().dataSource(dataSource).target("19").load().migrate();
            Long read = posting(jdbc, "read", "DONE", 0);
            Long failed = posting(jdbc, "failed", "FAILED", 3);
            posting(jdbc, "never tried", "WAITING", 0);
            Long analysis = jdbc.queryForObject("""
                    INSERT INTO analysis (job_posting_id, analyzed_content_hash, analyzed_at, model, is_software_developer, countries,
                                          cities, min_years, required_languages, work_mode, tech_stack, instructions_hash)
                    VALUES (?, 'older text', now(), 'claude-opus-5-6', true, '{DE}', '{Berlin}', 2, '{}', 'HYBRID', '{Java}', 'older')
                    RETURNING id""", Long.class, read);
            jdbc.update("INSERT INTO analysis_origin (analysis_id, fact, source, evidence) VALUES (?, 'PLACE', 'STATED', 'Berlin')", analysis);

            Flyway.configure().dataSource(dataSource).target("20").load().migrate();

            assertThat(jdbc.queryForList("SELECT posting_id FROM reading ORDER BY posting_id", Long.class)).containsExactly(read, failed);
            assertThat(jdbc.queryForMap("SELECT status, attempts, facts FROM reading WHERE posting_id = ?", failed))
                    .containsEntry("status", "FAILED").containsEntry("attempts", 3).containsEntry("facts", null);
            Map<String, Object> row = jdbc.queryForMap("SELECT read_hash, instructions_hash, facts::text FROM reading WHERE posting_id = ?", read);
            assertThat(row).containsEntry("read_hash", "older text").containsEntry("instructions_hash", "older");
            assertThat(new JsonMapper().readValue((String) row.get("facts"), Facts.class)).isEqualTo(new Facts(true, List.of("DE"),
                    List.of("Berlin"), 2, null, List.of(), null, WorkMode.HYBRID, null, List.of("Java"),
                    Map.of(Fact.PLACE, new Origin(Origin.Source.STATED, "Berlin"))));
        }
    }

    private static Long posting(JdbcTemplate jdbc, String id, String status, int attempts) {
        return jdbc.queryForObject("""
                INSERT INTO job_posting (company_id, external_id, title, location, description, url, content_hash, published_at,
                                         first_seen_at, last_seen_at, analysis_status, analysis_attempts)
                VALUES ((SELECT min(id) FROM company), ?, 'Backend Developer', 'Berlin', 'text', 'https://example.com', 'hash ' || ?, now(),
                        now(), now(), ?, ?)
                RETURNING id""", Long.class, id, id, status, attempts);
    }
}
