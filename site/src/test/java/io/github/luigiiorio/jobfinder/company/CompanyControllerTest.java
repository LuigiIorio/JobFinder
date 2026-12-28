package io.github.luigiiorio.jobfinder.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** GET /companies/failing on a real PostgreSQL. The companies arrive as messages. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CompanyControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    SiteCopy siteCopy;

    @Autowired
    CompanyRepository companyRepository;

    @BeforeEach
    void noFailures() {
        companyRepository.findAll().forEach(company -> works(company.getId(), company.getName()));
    }

    @Test
    void emptyWhenEverySyncWorks() throws Exception {
        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void listsOnlyFailingCompaniesLongestFirst() throws Exception {
        fail(1, "N26", Duration.ofHours(2));
        fail(2, "Monzo", Duration.ofDays(4));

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
        fail(1, "N26", Duration.ofHours(2));

        works(1, "N26");

        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void aCompanySwitchedOffStaysInTheListWithTheDate() throws Exception {
        Instant failedAt = Instant.now().minus(Duration.ofDays(8));
        siteCopy.receive(new CompanyMessage(1L, "N26", AtsType.GREENHOUSE, "n26", failedAt, failedAt, failedAt, failedAt, 12, Instant.now()));

        mockMvc.perform(get("/companies/failing").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$[*].company", contains("N26")))
                .andExpect(jsonPath("$[0].switchedOffAt").isNotEmpty());
        assertThat(companyRepository.countScanned().companies()).isEqualTo(companyRepository.findAll().stream()
                .filter(company -> company.getOpenings() != null).count() - 1);
    }

    private void fail(long id, String name, Duration ago) {
        Instant failedAt = Instant.now().minus(ago);
        siteCopy.receive(new CompanyMessage(id, name, AtsType.GREENHOUSE, name.toLowerCase(Locale.ROOT), null, null, failedAt, failedAt, null, null));
    }

    private void works(long id, String name) {
        siteCopy.receive(new CompanyMessage(id, name, AtsType.GREENHOUSE, name.toLowerCase(Locale.ROOT), Instant.now(), Instant.now(), null, null, 12, null));
    }
}
