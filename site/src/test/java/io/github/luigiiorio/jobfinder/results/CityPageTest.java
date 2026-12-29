package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The page of a city, that search engines can show. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CityPageTest {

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
        assertThat(page.select("meta[name=description]").attr("content")).startsWith("2 open developer jobs in Berlin");
        assertThat(page.select("h1").eachText()).containsExactly("Developer jobs in Berlin");
        assertThat(page.select("#count strong").text()).isEqualTo("2");
        assertThat(page.select(".card h2").eachText()).containsExactly("Hybrid Developer", "Office Developer");
        assertThat(page.select("#unsure").text()).startsWith("1 more job doesn't say the work mode.");
        assertThat(page.select("#filters input[checked]").eachAttr("value")).containsExactly("CITIES", "Berlin", "HYBRID", "ONSITE");

        assertThat(page.select(".welcome a").text()).isEqualTo("2 remote jobs you can do from Berlin");
        assertThat(open(page.select(".welcome a").attr("href")).select(".card h2").eachText()).containsExactly("Remote German Developer", "Remote Developer");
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

    private void job(long id, String title, String country, String city, WorkMode workMode) {
        MadeUpAd ad = MadeUpAd.of(id, title, NOW.plusSeconds(id)).arrivesIn(siteCopy);
        siteCopy.receive(ad.read(new Facts(true, List.of(country), city == null ? List.of() : List.of(city), null, null, List.of(), null, workMode, null,
                List.of(), Map.of()), NOW));
    }
}
