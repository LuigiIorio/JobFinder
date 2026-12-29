package io.github.luigiiorio.jobfinder.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The count of the visits, on a real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VisitTest {

    private static final String FIREFOX = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0";
    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";
    private static final Instant MONDAY = Instant.parse("2027-01-04T12:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2027-01-05T12:00:00Z");

    @Autowired
    MockMvc mockMvc;
    @Autowired
    VisitService visits;
    @Autowired
    JdbcClient database;

    @BeforeEach
    void noVisits() {
        for (String table : List.of("visit_origin", "visit_day", "visitor_today", "visit_secret")) {
            database.sql("delete from " + table).update();
        }
    }

    @Test
    void theSameVisitorCountsOnceInADayAndAgainTheDayAfter() {
        visits.count(page("10.0.0.1", FIREFOX, "linkedin.com", "DE"), MONDAY);
        visits.count(page("10.0.0.1", FIREFOX, "github.com", "DE"), MONDAY); // back from the login: the visitor still comes from LinkedIn
        visits.count(new Visit("10.0.0.1", FIREFOX, false, true, false, null, "DE"), MONDAY);
        visits.count(new Visit("10.0.0.1", FIREFOX, false, false, true, null, "DE"), MONDAY);
        visits.count(page("10.0.0.1", CHROME, null, null), MONDAY);
        visits.count(page("10.0.0.2", FIREFOX, null, "IT"), MONDAY);
        visits.count(page("10.0.0.1", FIREFOX, null, "DE"), TUESDAY);

        VisitReport report = visits.report(TUESDAY);
        assertThat(report.since()).isEqualTo(LocalDate.of(2027, 1, 4));
        assertThat(report.days()).extracting(VisitReport.Day::numbers)
                .containsExactly(new VisitReport.Numbers(3, 4, 1, 1), new VisitReport.Numbers(1, 1, 0, 0));
        assertThat(report.periods()).extracting(period -> period.numbers().visitors()).containsExactly(1, 4, 4, 4);
        assertThat(report.sites()).containsExactly(new VisitReport.Row("linkedin.com", List.of(0, 1, 1, 1)),
                new VisitReport.Row("Diretto o non detto dal browser", List.of(1, 3, 3, 3)));
        assertThat(report.countries()).containsExactly(new VisitReport.Row("Germania", List.of(1, 2, 2, 2)),
                new VisitReport.Row("Italia", List.of(0, 1, 1, 1)), new VisitReport.Row("Non si sa", List.of(0, 1, 1, 1)));
    }

    @Test
    void thePeriodsEndOnTheRightDayInBerlin() {
        visits.count(page("10.0.0.1", FIREFOX, null, null), Instant.parse("2027-01-04T22:59:00Z")); // 4 January, 23:59
        visits.count(page("10.0.0.1", FIREFOX, null, null), Instant.parse("2027-01-04T23:01:00Z")); // 5 January, 00:01
        assertThat(visitors("2027-01-10T12:00:00Z")).containsExactly(0, 2, 2, 2);
        assertThat(visitors("2027-01-11T12:00:00Z")).containsExactly(0, 1, 2, 2);
        assertThat(visitors("2027-02-03T12:00:00Z")).containsExactly(0, 0, 1, 2);
        assertThat(visitors("2027-02-04T12:00:00Z")).containsExactly(0, 0, 0, 2);
        assertThat(visits.report(Instant.parse("2027-02-04T12:00:00Z")).days()).hasSize(30);
    }

    @Test
    void afterTheDayTheSecretAndTheCodesAreGoneAndTheTotalsStay() {
        visits.count(page("10.0.0.1", FIREFOX, null, null), MONDAY);
        byte[] monday = database.sql("select code from visitor_today").query(byte[].class).single();
        assertThat(new String(monday, StandardCharsets.ISO_8859_1)).hasSize(32).doesNotContain("10.0.0.1");
        visits.count(page("10.0.0.1", FIREFOX, null, null), TUESDAY);
        visits.forgetTheDaysBefore(TUESDAY);

        assertThat(database.sql("select day from visit_secret").query(LocalDate.class).list()).containsExactly(LocalDate.of(2027, 1, 5));
        assertThat(database.sql("select code from visitor_today").query(byte[].class).single()).isNotEqualTo(monday);
        assertThat(visits.report(TUESDAY).periods().getLast().numbers().visitors()).isEqualTo(2);
    }

    /** As with two copies of the site: they all make the secret and the first row together. */
    @Test
    void manyAtTheSameTimeAreCountedRight() throws Exception {
        try (ExecutorService copies = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 80; i++) {
                String address = "10.0.0." + i % 10;
                copies.submit(() -> visits.count(page(address, FIREFOX, "linkedin.com", "DE"), MONDAY));
            }
            copies.shutdown();
            assertThat(copies.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(visits.report(MONDAY).periods().getFirst().numbers()).isEqualTo(new VisitReport.Numbers(10, 80, 0, 0));
        assertThat(visits.report(MONDAY).sites()).containsExactly(new VisitReport.Row("linkedin.com", List.of(10, 10, 10, 10)));
    }

    @Test
    void aProgramCannotMakeTheNumbersGrowForever() {
        for (int i = 0; i < VisitService.MOST_IN_A_DAY + 5; i++) {
            visits.count(page("10.0.0.1", FIREFOX, null, null), MONDAY);
        }
        assertThat(visits.report(MONDAY).periods().getFirst().numbers().pages()).isEqualTo(VisitService.MOST_IN_A_DAY);
    }

    @Test
    void aPageOpenedInABrowserIsCountedAndShownToTheAdministrator() throws Exception {
        mockMvc.perform(seen(FIREFOX).param("page", "true").param("ad", "true").param("from", "www.LinkedIn.com").param("zone", "Europe/Rome"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        await().untilAsserted(() -> assertThat(today()).isEqualTo(new VisitReport.Numbers(1, 1, 1, 0)));
        mockMvc.perform(get("/visits").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("somma dei visitatori giornalieri")))
                .andExpect(content().string(containsString("linkedin.com"))).andExpect(content().string(containsString("Italia")))
                .andExpect(content().string(not(containsString("src=\"/seen.js\""))));
    }

    @Test
    void thePageOpensAlsoWithoutVisits() throws Exception {
        mockMvc.perform(get("/visits").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ancora nessuna visita")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)", "ELB-HealthChecker/2.0", "curl/8.17.0",
            "Java-http-client/25", "Mozilla/5.0 (X11; Linux x64) HeadlessChrome/143.0.0.0", "Mozilla/5.0 (compatible; AhrefsSiteAudit/6.1; crawler)",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Claude/20.3155.2 Chrome/156.0.8078.159 Safari/537.36 MSIX"})
    void botsAreNotCounted(String browser) throws Exception {
        mockMvc.perform(seen(browser).param("page", "true")).andExpect(status().isNoContent());
        assertNobodyElseThan("10.0.0.9");
    }

    @Test
    void theAdministratorAnotherSiteAndAStrangeRequestAreNotCounted() throws Exception {
        mockMvc.perform(seen(FIREFOX).param("page", "true").with(httpBasic("admin", "local"))).andExpect(status().isNoContent());
        mockMvc.perform(seen(FIREFOX).param("page", "true").header("Sec-Fetch-Site", "cross-site")).andExpect(status().isNoContent());
        mockMvc.perform(seen(FIREFOX)).andExpect(status().isNoContent());
        assertNobodyElseThan("10.0.0.9");
    }

    @Test
    void aStrangeOriginIsNotSaved() throws Exception {
        for (String from : List.of("localhost", "<b>x</b>.com", "a".repeat(200) + ".com", "linkedin.com/in/anna")) {
            mockMvc.perform(seen(FIREFOX).param("page", "true").param("from", from).param("zone", "Nowhere/City"));
        }
        await().untilAsserted(() -> assertThat(today().pages()).isEqualTo(4));
        assertThat(database.sql("select count(*) from visit_origin").query(Integer.class).single()).isZero();
    }

    /** The visits are counted one at a time: when this one is in, the ones before it have been looked at too. */
    private void assertNobodyElseThan(String address) throws Exception {
        mockMvc.perform(seen(FIREFOX).param("apply", "true").with(request -> {
            request.setRemoteAddr(address);
            return request;
        }));
        await().untilAsserted(() -> assertThat(today()).isEqualTo(new VisitReport.Numbers(1, 0, 0, 1)));
    }

    private VisitReport.Numbers today() {
        return visits.report(Instant.now()).periods().getFirst().numbers();
    }

    private List<Integer> visitors(String now) {
        return visits.report(Instant.parse(now)).periods().stream().map(period -> period.numbers().visitors()).toList();
    }

    private static Visit page(String address, String browser, String site, String country) {
        return new Visit(address, browser, true, false, false, site, country);
    }

    private static MockHttpServletRequestBuilder seen(String browser) {
        return post("/seen").header("User-Agent", browser);
    }
}
