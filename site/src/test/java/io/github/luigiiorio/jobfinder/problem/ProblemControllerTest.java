package io.github.luigiiorio.jobfinder.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.List;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** "Feedback" on a real PostgreSQL. Every test sends from a computer of its own, because the limit is for each one. */
@SpringBootTest(properties = "jobfinder.problem.per-day=8")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProblemControllerTest {

    private static final String FORM = "/feedback";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ProblemReportRepository repository;
    @Autowired
    ProblemReportService service;

    @BeforeEach
    void noReports() {
        repository.deleteAllInBatch();
    }

    @Test
    void savesTheReportWithThePage() throws Exception {
        send(report("10.0.0.1", " The level is wrong\r\nIt is senior ").param("email", " anna@example.com ").param("page", "/postings/7"))
                .andExpect(redirectedUrl(FORM + "?sent"));
        mockMvc.perform(get(FORM).param("sent", "")).andExpect(content().string(containsString("Thank you, this really helps. I read every message.")));

        ProblemReport saved = repository.findAll().getFirst();
        assertThat(saved.getMessage()).isEqualTo("The level is wrong\nIt is senior");
        assertThat(saved.getEmail()).isEqualTo("anna@example.com");
        assertThat(saved.getPage()).isEqualTo("/postings/7");
        mockMvc.perform(get("/problem-reports").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$[0].page").value("/postings/7")).andExpect(jsonPath("$[0].email").value("anna@example.com"));
    }

    @Test
    void theEmailAndThePageCanBeMissing() throws Exception {
        send(report("10.0.0.2", "Broken").param("email", "")).andExpect(redirectedUrl(FORM + "?sent"));
        assertThat(repository.findAll()).singleElement().satisfies(report -> {
            assertThat(report.getEmail()).isNull();
            assertThat(report.getPage()).isNull();
        });
    }

    @Test
    void thePageComesFromTheLinkOrFromTheBrowserButNeverFromAnotherSite() throws Exception {
        mockMvc.perform(get(FORM).param("page", "/postings/7").header("Referer", "http://localhost/"))
                .andExpect(content().string(containsString("name=\"page\" value=\"/postings/7\"")));
        mockMvc.perform(get(FORM).header("Referer", "http://localhost/?days=7"))
                .andExpect(content().string(containsString("name=\"page\" value=\"/?days=7\"")));
        for (String before : List.of("https://other.example.com/secret", "not an address", "http://localhost/" + "a".repeat(600))) {
            mockMvc.perform(get(FORM).header("Referer", before)).andExpect(status().isOk()).andExpect(content().string(not(containsString("name=\"page\""))));
        }
    }

    @Test
    void aPageWithANewLineCannotWriteInTheLog() throws Exception {
        send(report("10.0.0.6", "Broken").param("page", "/x\n2026-12-29 ERROR 1 --- fake")).andExpect(redirectedUrl(FORM + "?sent"));
        send(report("10.0.0.6", "Broken again").param("page", "/x ERROR y")).andExpect(redirectedUrl(FORM + "?sent"));
        assertThat(repository.findAll()).hasSize(2).allSatisfy(report -> assertThat(report.getPage()).isNull());
    }

    @Test
    void aMistakeIsExplainedAndTheTextIsNotLost() throws Exception {
        send(report("10.0.0.3", "  ")).andExpect(status().isOk()).andExpect(content().string(containsString("Please write what happened, or what you would like.")));
        send(report("10.0.0.3", "a".repeat(2001))).andExpect(content().string(containsString("too long")));
        send(report("10.0.0.3", "<b>Broken</b>").param("email", "anna").param("page", "/contact"))
                .andExpect(content().string(containsString("does not look right")))
                .andExpect(content().string(containsString("&lt;b&gt;Broken&lt;/b&gt;</textarea>")))
                .andExpect(content().string(containsString("value=\"/contact\"")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void oneComputerSendsFiveInAnHourAndTheOthersStillCan() throws Exception {
        for (int i = 0; i < 5; i++) {
            send(report("10.0.0.4", "Broken " + i)).andExpect(redirectedUrl(FORM + "?sent"));
        }
        send(report("10.0.0.4", "Once more")).andExpect(status().isOk()).andExpect(content().string(containsString("Too many messages")))
                .andExpect(content().string(containsString("Once more</textarea>")));
        send(report("10.0.0.5", "Another person")).andExpect(redirectedUrl(FORM + "?sent"));
        assertThat(repository.count()).isEqualTo(6);
    }

    /** The browser sends both when the answer to the first click is slow. The second one also says "Thank you", and does not count. */
    @Test
    void aDoubleClickOnSendSavesOneReport() throws Exception {
        for (int i = 0; i < 7; i++) {
            send(report("10.0.0.8", "Broken").param("page", "/postings/7")).andExpect(redirectedUrl(FORM + "?sent"));
        }
        assertThat(repository.count()).isEqualTo(1);
        send(report("10.0.0.8", "Broken").param("page", "/postings/8")).andExpect(redirectedUrl(FORM + "?sent"));
        send(report("10.0.0.8", "Broken")).andExpect(redirectedUrl(FORM + "?sent"));
        assertThat(repository.count()).isEqualTo(3);
    }

    @Test
    void twoClicksAtTheSameMomentSaveOneReport() {
        Instant now = Instant.now();
        try (var clicks = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 5; i++) {
                clicks.submit(() -> service.save("Broken", null, null, "10.0.0.9", now));
            }
        }
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void theSameReportLaterIsAnotherOne() {
        Instant now = Instant.now();
        service.save("Broken", null, null, "10.0.0.10", now.minusSeconds(601));
        service.save("Broken", null, null, "10.0.0.10", now);
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void afterAnHourTheSameComputerCanSendAgain() {
        ReportLimit limit = new ReportLimit(1);
        Instant now = Instant.parse("2027-01-10T10:00:00Z");
        assertThat(limit.allows("a", now)).isTrue();
        assertThat(limit.allows("a", now.plusSeconds(3599))).isFalse();
        assertThat(limit.allows("a", now.plusSeconds(3600))).isTrue();
        limit.forgetOlderThanAnHour(now.plusSeconds(7200));
        assertThat(limit.addresses()).isZero();
    }

    @Test
    void manyComputersTogetherHaveALimitInADay() throws Exception {
        for (int i = 0; i < 8; i++) {
            send(report("10.0.1." + i, "Spam " + i)).andExpect(redirectedUrl(FORM + "?sent"));
        }
        send(report("10.0.1.9", "Spam")).andExpect(content().string(containsString("Too many messages")));
        assertThat(repository.count()).isEqualTo(8);
    }

    @Test
    void aProgramThatFillsInEveryFieldSavesNothing() throws Exception {
        send(report("10.0.0.6", "Buy this").param("website", "https://spam.example.com")).andExpect(redirectedUrl(FORM + "?sent"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void aFormSentByAnotherSiteSavesNothing() throws Exception {
        mockMvc.perform(post(FORM).param("message", "Broken")).andExpect(redirectedUrl("/?expired"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void aReportIsDeletedAfter12Months() {
        service.save("Old", null, null, "10.0.0.7", Instant.parse("2027-01-10T10:00:00Z"));
        assertThat(service.deleteOldReports(Instant.parse("2028-01-10T09:00:00Z"))).isZero();
        assertThat(service.deleteOldReports(Instant.parse("2028-01-10T11:00:00Z"))).isEqualTo(1);
    }

    private ResultActions send(MockHttpServletRequestBuilder report) throws Exception {
        return mockMvc.perform(report);
    }

    private static MockHttpServletRequestBuilder report(String computer, String message) {
        return post(FORM).with(csrf()).with(request -> {
            request.setRemoteAddr(computer);
            return request;
        }).param("message", message);
    }
}
