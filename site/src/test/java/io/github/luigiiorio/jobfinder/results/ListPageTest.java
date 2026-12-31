package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The lists with an address of their own, that search engines can show. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ListPageTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    SiteCopy siteCopy;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void hasTheJobsInTheCityAndTheRemoteOnesAreOneClickAway() throws Exception {
        job(1, "Office Developer", "DE", "Berlin", WorkMode.ONSITE);
        job(2, "Hybrid Developer", "DE", "Berlin", WorkMode.HYBRID);
        job(3, "Remote Developer", "DE", "Berlin", WorkMode.REMOTE);
        job(4, "Remote German Developer", "DE", null, WorkMode.REMOTE);
        job(5, "Munich Developer", "DE", "Munich", WorkMode.HYBRID);
        job(6, "Silent Developer", "DE", "Berlin", null);

        Document page = open("/jobs/berlin");
        assertThat(page.title()).isEqualTo("Developer jobs in Berlin - JobFinder");
        assertThat(page.select("meta[name=description]").attr("content")).startsWith("Developer jobs in Berlin: 2 open today");
        assertThat(page.select("h1").eachText()).containsExactly("Developer jobs in Berlin");
        assertThat(page.select("#count strong").text()).isEqualTo("2");
        assertThat(page.select(".card h2").eachText()).containsExactly("Hybrid Developer", "Office Developer");
        assertThat(page.select("#unsure").text()).startsWith("1 more job doesn't say the work mode.");
        assertThat(page.select("#filters input[checked]").eachAttr("value")).containsExactly("CITIES", "Berlin", "HYBRID", "ONSITE");

        assertThat(page.select(".welcome a").text()).isEqualTo("2 remote jobs you can do from Berlin");
        assertThat(open(page.select(".welcome a").attr("href")).select(".card h2").eachText()).containsExactly("Remote Developer", "Remote German Developer"); // the one that names Berlin first
    }

    @Test
    void withoutRemoteJobsItDoesNotNameThem() throws Exception {
        job(1, "Office Developer", "DE", "Berlin", WorkMode.ONSITE);
        assertThat(open("/jobs/berlin").select(".welcome").text()).isEqualTo("Developer jobs in Berlin In the office or hybrid.");
    }

    /** Who chose Italy last time still finds Berlin here, and Italy again on the home page. */
    @Test
    void doesNotLookAtTheSavedFiltersAndDoesNotChangeThem() throws Exception {
        job(1, "Berlin Developer", "DE", "Berlin", WorkMode.ONSITE);
        job(2, "Milan Developer", "IT", "Milan", WorkMode.ONSITE);
        Cookie italy = mockMvc.perform(post("/filters").with(csrf()).param("where", "COUNTRIES").param("countries", "IT")).andReturn().getResponse().getCookie("filters");

        assertThat(mockMvc.perform(get("/jobs/berlin").cookie(italy)).andReturn().getResponse()).satisfies(answer -> {
            assertThat(Jsoup.parse(answer.getContentAsString()).select(".card h2").eachText()).containsExactly("Berlin Developer");
            assertThat(answer.getCookie("filters")).isNull();
        });
        assertThat(open("/", italy).select(".card h2").eachText()).containsExactly("Milan Developer");
    }

    @Test
    void aSearchEngineKeepsOneAddressForEachList() throws Exception {
        assertThat(canonical("/jobs/berlin")).isEqualTo("https://jobfinderfordevs.com/jobs/berlin");
        assertThat(canonical("/")).isEqualTo("https://jobfinderfordevs.com/");
        assertThat(canonical("/?where=CITIES&cities=Berlin&page=2")).isEqualTo("https://jobfinderfordevs.com/");
    }

    @Test
    void theOtherListsHaveTheirFilters() throws Exception {
        job(1, "Junior Developer", "FR", "Paris", WorkMode.ONSITE, Seniority.JUNIOR, false, "English");
        job(2, "Senior Developer", "DE", "Munich", WorkMode.HYBRID, Seniority.SENIOR, null, "English");
        job(3, "German Developer", "DE", "Munich", WorkMode.HYBRID, Seniority.JUNIOR, true, "English", "German");

        assertThat(titles("/jobs/junior")).containsExactly("Junior Developer");
        assertThat(titles("/jobs/germany-in-english")).containsExactly("Senior Developer");
        assertThat(titles("/jobs/relocation")).containsExactly("Junior Developer");
        assertThat(open("/jobs/relocation").select(".welcome").text())
                .isEqualTo("Developer jobs in Europe, relocation welcome These ads talk about moving there, or about a visa. The sentence is in each ad.");
    }

    /** The label, the button and the page come from one rule: the same ads, with the sentence that says it. */
    @Test
    void theLabelTheButtonAndThePageOfTheRelocationShowTheSameAds() throws Exception {
        relocation(1, "Helped Developer", false, new Origin(Origin.Source.STATED, "We offer relocation support to Berlin"));
        relocation(2, "Anywhere Developer", false, new Origin(Origin.Source.STATED, "Work from anywhere in the world"));
        relocation(3, "Guessed Developer", false, new Origin(Origin.Source.INFERRED, "The ad offers relocation, so one can move there."));
        relocation(4, "Resident Developer", true, new Origin(Origin.Source.STATED, "You must be based in Germany"));
        relocation(5, "Silent Developer", null, null);

        assertThat(titles("/")).hasSize(5);
        assertThat(open("/").select(".card:has(.moving) h2").eachText()).containsExactly("Helped Developer");
        assertThat(open("/").select(".card:has(.residents) h2").eachText()).containsExactly("Resident Developer");
        for (String address : List.of("/jobs/relocation", "/?where=EVERYWHERE&relocation=OPEN_TO_RELOCATION",
                "/?where=EVERYWHERE&relocation=NOT_ONLY_RESIDENTS,OPEN_TO_RELOCATION")) {
            assertThat(titles(address)).containsExactly("Helped Developer");
            assertThat(open(address).select("#unsure").text()).startsWith("3 more jobs don't say if you can relocate");
            assertThat(open(address).select("[name=relocation]").hasAttr("checked")).isTrue();
        }
        assertThat(titles("/?where=EVERYWHERE&relocation=NOT_ONLY_RESIDENTS")).hasSize(5);
        assertThat(open("/?where=EVERYWHERE&relocation=NOT_ONLY_RESIDENTS").select("[name=relocation]").hasAttr("checked")).isFalse();

        assertThat(relocationInTheAd(1)).isEqualTo("Relocation welcome We offer relocation support to Berlin");
        assertThat(relocationInTheAd(4)).isEqualTo("Must already live there You must be based in Germany");
        assertThat(relocationInTheAd(2)).isEmpty();
        assertThat(open("/postings/2").select(".not-stated").text()).contains("relocation");
    }

    private String relocationInTheAd(int id) throws Exception {
        return open("/postings/" + id).select(".facts div:has(dt:containsOwn(Relocation)) dd").text();
    }

    private void relocation(long id, String title, Boolean onlyResidents, Origin origin) {
        MadeUpAd ad = MadeUpAd.of(id, title, NOW.plusSeconds(id)).arrivesIn(siteCopy);
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), null, null, List.of(), onlyResidents, null, null, List.of(),
                origin == null ? Map.of() : Map.of(Fact.RESIDENCE, origin)), NOW));
    }

    @Test
    void onePageHasAllOfThemWithTheirNumbers() throws Exception {
        job(1, "Office Developer", "DE", "Berlin", WorkMode.ONSITE);
        job(2, "Remote Developer", "DE", "Berlin", WorkMode.REMOTE);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(open("/jobs").select(".job-lists li").eachText()).contains("Berlin 1", "Milan 0"));
        for (String address : open("/jobs").select(".job-lists a").eachAttr("href")) {
            assertThat(open(address).select("h1").text()).contains("eveloper jobs in ");
        }
        assertThat(open("/").select("footer a[href=/jobs]")).hasSize(1);
    }

    /** If a list is added in one place only, this fails. */
    @Test
    void theMapOfTheSiteHasAllOfThem() throws Exception {
        String map = mockMvc.perform(get("/sitemap.xml")).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(map, Parser.xmlParser()).select("loc").eachText()).filteredOn(page -> page.contains("/jobs/")).containsExactlyInAnyOrderElementsOf(
                Stream.concat(ListPage.CITIES.stream(), ListPage.OTHERS.stream()).map(page -> "https://jobfinderfordevs.com/jobs/" + page.address()).toList());
        assertThat(ListPage.CITIES).allSatisfy(page -> assertThat(Cities.contains(page.name())).isTrue());
    }

    @Test
    void withFewJobsSearchEnginesDoNotShowIt() throws Exception {
        for (int id = 1; id < ListPage.FEW_JOBS; id++) {
            job(id, "Developer " + id, "DE", "Berlin", WorkMode.ONSITE);
        }
        assertThat(open("/jobs/berlin").select("meta[name=robots]").attr("content")).isEqualTo("noindex");
        job(ListPage.FEW_JOBS, "Developer " + ListPage.FEW_JOBS, "DE", "Berlin", WorkMode.ONSITE);
        assertThat(open("/jobs/berlin").select("meta[name=robots]")).isEmpty();
        assertThat(open("/").select("meta[name=robots]")).isEmpty();
    }

    @Test
    void anotherCityHasNoPage() throws Exception {
        for (String address : List.of("/jobs/atlantis", "/jobs/Berlin", "/jobs/")) {
            mockMvc.perform(get(address)).andExpect(status().isNotFound());
        }
    }

    private String canonical(String address) throws Exception {
        return open(address).select("link[rel=canonical]").attr("href");
    }

    private Document open(String address, Cookie... cookies) throws Exception {
        MockHttpServletRequestBuilder request = get(URI.create(address));
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return Jsoup.parse(mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private List<String> titles(String address) throws Exception {
        return open(address).select(".card h2").eachText();
    }

    private void job(long id, String title, String country, String city, WorkMode workMode) {
        job(id, title, country, city, workMode, null, null);
    }

    private void job(long id, String title, String country, String city, WorkMode workMode, Seniority level, Boolean onlyResidents, String... languages) {
        MadeUpAd ad = MadeUpAd.of(id, title, NOW.plusSeconds(id)).arrivesIn(siteCopy);
        siteCopy.receive(ad.read(new Facts(true, List.of(country), city == null ? List.of() : List.of(city), null, level, List.of(languages), onlyResidents, workMode, null,
                List.of(), Boolean.FALSE.equals(onlyResidents) ? Map.of(Fact.RESIDENCE, new Origin(Origin.Source.STATED, "We help you to move here")) : Map.of()), NOW));
    }
}
