package io.github.luigiiorio.jobfinder.company;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** GET /companies/failing on a real PostgreSQL. Companies come from migration V2. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CompanyControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void noFailures() {
        jdbcTemplate.update("UPDATE company SET last_synced_at = NULL, failing_since = NULL, last_failed_at = NULL, failed_attempts = 0");
    }

    @Test
    void emptyWhenEverySyncWorks() throws Exception {
        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void listsOnlyFailingCompaniesLongestFirst() throws Exception {
        fail("n26", Duration.ofHours(2));
        fail("monzo", Duration.ofDays(4));

        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].company", contains("Monzo", "N26")))
                .andExpect(jsonPath("$[*].daysFailing", contains(4, 0)))
                .andExpect(jsonPath("$[0].atsType").value("GREENHOUSE"))
                .andExpect(jsonPath("$[0].boardSlug").value("monzo"))
                .andExpect(jsonPath("$[0].failingSince").isNotEmpty())
                .andExpect(jsonPath("$[0].lastFailedAt").isNotEmpty());
    }

    @Test
    void companyLeavesTheListWhenTheSyncWorksAgain() throws Exception {
        fail("n26", Duration.ofHours(2));

        Company n26 = find("n26");
        n26.syncSucceeded(Instant.now(), 12);
        companyRepository.save(n26);

        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$", empty()));
    }

    private void fail(String slug, Duration ago) {
        Company company = find(slug);
        Instant failedAt = Instant.now().minus(ago);
        company.syncFailed(failedAt, failedAt);
        companyRepository.save(company);
    }

    private Company find(String slug) {
        return companyRepository.findAll().stream()
                .filter(company -> company.getBoardSlug().equals(slug))
                .findFirst()
                .orElseThrow();
    }
}
