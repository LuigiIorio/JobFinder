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
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.filter.ChosenCity;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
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
        for (String table : List.of("visit_origin", "visit_filter", "visit_day", "visitor_today", "visit_secret")) {
            database.sql("delete from " + table).update();
        }
    }

    @Test
    void theSameVisitorCountsOnceInADayAndAgainTheDayAfter() {
        visits.count(page("10.0.0.1", FIREFOX, "linkedin.com", "DE"), MONDAY);
        visits.count(page("10.0.0.1", FIREFOX, "github.com", "DE"), MONDAY); // back from the login: the visitor still comes from LinkedIn
        visits.count(new Visit("10.0.0.1", FIREFOX, false, true, false, null, null, "DE"), MONDAY);
        visits.count(new Visit("10.0.0.1", FIREFOX, false, false, true, null, null, "DE"), MONDAY);
        visits.count(page("10.0.0.1", CHROME, null, null), MONDAY);
        visits.count(page("10.0.0.2", FIREFOX, null, "IT"), MONDAY);
        visits.count(page("10.0.0.1", FIREFOX, null, "DE"), TUESDAY);

        VisitReport report = visits.report(TUESDAY);
        assertThat(report.since()).isEqualTo(LocalDate.of(2027, 1, 4));
        assertThat(report.days()).extracting(VisitReport.Day::numbers)
                .containsExactly(new VisitReport.Numbers(3, 4, 1, 1, 1, 0, 0), new VisitReport.Numbers(1, 1, 0, 0, 0, 0, 0));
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

    @Test
    void whoClicksApplyManyTimesIsOneVisitorOfTheDay() {
        visits.count(apply("10.0.0.1"), MONDAY);
        visits.count(apply("10.0.0.1"), MONDAY);
        visits.count(apply("10.0.0.2"), MONDAY);
        visits.count(page("10.0.0.3", FIREFOX, null, null), MONDAY);
        visits.count(apply("10.0.0.1"), TUESDAY);
        assertThat(visits.report(TUESDAY).days()).extracting(VisitReport.Day::numbers)
                .containsExactly(new VisitReport.Numbers(3, 1, 0, 3, 2, 0, 0), new VisitReport.Numbers(1, 0, 0, 1, 1, 0, 0));
    }

    @Test
    void aFilterIsChosenOnceAndAnEmptySearchCountsForAllItsFilters() {
        FilterSettings berlin = filters(List.of("Berlin"), List.of());
        FilterSettings juniorInBerlin = filters(List.of("Berlin"), List.of(Seniority.JUNIOR));
        visits.count(search(Search.of(berlin, List.of("cities:Berlin"), false)), MONDAY);
        visits.count(search(Search.of(juniorInBerlin, List.of("levels:JUNIOR"), true)), MONDAY);
        visits.count(search(Search.of(berlin, List.of(), false)), TUESDAY); // "Junior" taken away: nothing was chosen

        VisitReport report = visits.report(TUESDAY);
        assertThat(report.periods().getLast().numbers()).isEqualTo(new VisitReport.Numbers(2, 0, 0, 0, 0, 3, 1));
        assertThat(report.chosen()).containsExactly(new VisitReport.Row("Città: Berlin, Germany", List.of(0, 1, 1, 1)),
                new VisitReport.Row("Livello: junior", List.of(0, 1, 1, 1)));
        assertThat(report.nothing()).isEqualTo(report.chosen());
    }

    @Test
    void whatIsNotAFilterOfTheListIsNotCounted() {
        assertThat(Search.of(FilterSettings.NONE, List.of("levels:JUNIOR"), true)).isNull();
        Search search = Search.of(filters(List.of("Berlin", "Nowhere"), List.of()), List.of("cities:Nowhere", "<b>", "where:CITIES"), false);
        assertThat(search.filters()).containsExactly(new Search.Filter("cities", "Berlin, Germany"));
        assertThat(search.chosen()).isEmpty();
    }

    /** In the address most cities are a number. */
    @Test
    void aCityIsSavedWithItsName() {
        String augsburg = ChosenCity.keyOf(CityFinder.find("Augsburg", List.of("DE"), null).city());
        assertThat(augsburg).containsOnlyDigits();
        Search search = Search.of(filters(List.of("Berlin", augsburg), List.of()), List.of("cities:" + augsburg), false);
        assertThat(search.filters()).containsExactlyInAnyOrder(new Search.Filter("cities", "Berlin, Germany"), new Search.Filter("cities", "Augsburg, Germany"));
        assertThat(search.chosen()).containsExactly(new Search.Filter("cities", "Augsburg, Germany"));
    }

    @Test
    void aSearchOfTheBrowserIsCounted() throws Exception {
        mockMvc.perform(seen(FIREFOX).param("search", "true").param("where", "COUNTRIES").param("countries", "DE,IT").param("workModes", "ONSITE")
                .param("chosen", "countries:IT,workModes:ONSITE").param("nothing", "true")).andExpect(status().isNoContent());
        mockMvc.perform(seen(FIREFOX).param("search", "true").param("where", "EVERYWHERE").param("nothing", "true")).andExpect(status().isNoContent());
        await().untilAsserted(() -> assertThat(today()).isEqualTo(new VisitReport.Numbers(1, 0, 0, 0, 0, 1, 1)));
        VisitReport report = visits.report(Instant.now());
        assertThat(report.chosen()).extracting(VisitReport.Row::name).containsExactly("Modalità: onsite", "Paese: Italia");
        assertThat(report.nothing()).extracting(VisitReport.Row::name).containsExactly("Modalità: onsite", "Paese: Germania", "Paese: Italia");
        mockMvc.perform(get("/visits").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Cosa cercano"))).andExpect(content().string(containsString("Paese: Italia")))
                .andExpect(content().string(containsString("Filtri delle ricerche senza lavori")));
    }

    /** Nothing in the tables that stay can say who made a search, or which filters were together. */
    @Test
    void theTablesThatStayHaveOnlyNumbersOfADay() {
        assertThat(database.sql("select table_name || '.' || column_name from information_schema.columns where table_name in ('visit_day', 'visit_filter')")
                .query(String.class).list()).containsExactlyInAnyOrder("visit_day.day", "visit_day.visitors", "visit_day.pages", "visit_day.ads_opened",
                "visit_day.apply_clicks", "visit_day.apply_visitors", "visit_day.searches", "visit_day.searches_without_jobs", "visit_filter.day",
                "visit_filter.kind", "visit_filter.value", "visit_filter.chosen", "visit_filter.without_jobs");
    }

    @Test
    void anAccountComesBackWhenItIsSeenAfterTheDayItWasMade() {
        try {
            for (String seen : List.of("2027-01-04T12:00:00Z", "2027-01-04T12:00:00Z", "2027-01-06T12:00:00Z")) {
                database.sql("insert into account (email, name, created_at, last_seen_at) values (gen_random_uuid()::text, 'Anna', '2027-01-04T12:00:00Z', ?::timestamptz)")
                        .param(seen).update();
            }
            assertThat(visits.report(TUESDAY).accounts()).isEqualTo(new VisitReport.Accounts(3, 1));
        } finally {
            database.sql("delete from account").update();
        }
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
        assertThat(visits.report(MONDAY).periods().getFirst().numbers()).isEqualTo(new VisitReport.Numbers(10, 80, 0, 0, 0, 0, 0));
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
        await().untilAsserted(() -> assertThat(today()).isEqualTo(new VisitReport.Numbers(1, 1, 1, 0, 0, 0, 0)));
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
        await().untilAsserted(() -> assertThat(today()).isEqualTo(new VisitReport.Numbers(1, 0, 0, 1, 1, 0, 0)));
    }

    private VisitReport.Numbers today() {
        return visits.report(Instant.now()).periods().getFirst().numbers();
    }

    private List<Integer> visitors(String now) {
        return visits.report(Instant.parse(now)).periods().stream().map(period -> period.numbers().visitors()).toList();
    }

    private static Visit page(String address, String browser, String site, String country) {
        return new Visit(address, browser, true, false, false, null, site, country);
    }

    private static Visit apply(String address) {
        return new Visit(address, FIREFOX, false, false, true, null, null, null);
    }

    private static Visit search(Search search) {
        return new Visit("10.0.0.1", FIREFOX, false, false, false, search, null, null);
    }

    private static FilterSettings filters(List<String> cities, List<Seniority> levels) {
        return new FilterSettings(FilterSettings.Where.CITIES, null, cities, levels, null, null, null);
    }

    private static MockHttpServletRequestBuilder seen(String browser) {
        return post("/seen").header("User-Agent", browser);
    }
}
