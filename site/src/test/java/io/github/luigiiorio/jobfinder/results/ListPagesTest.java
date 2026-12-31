package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;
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
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

/** The list, 25 jobs at a time: here there are 60, and job 60 is the newest. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ListPagesTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ResultsService service;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    SiteCopy siteCopy;

    @BeforeEach
    void sixtyJobs() {
        emptyDatabase();
        for (int id = 1; id <= 60; id++) {
            MadeUpAd ad = MadeUpAd.of(id, "Developer " + id, NOW.minusSeconds(3600L * (100 - id))).arrivesIn(siteCopy);
            siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), null, null, List.of(), null, null, null, List.of(), Map.of()), NOW));
        }
    }

    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void everyJobIsInOnePageOnlyTheNewestFirst() {
        assertThat(ids(1)).hasSize(25).startsWith(60L, 59L).endsWith(36L);
        assertThat(ids(2)).hasSize(25).startsWith(35L).endsWith(11L);
        assertThat(ids(3)).hasSize(10).startsWith(10L).endsWith(1L);
        assertThat(page(2, Marks.NONE, null)).satisfies(page -> {
            assertThat(page.shown()).isEqualTo(60); // the number at the top is about all the pages
            assertThat(page.pages()).isEqualTo(3);
        });
    }

    @Test
    void aPageThatDoesNotExistIsTheNearestOne() {
        assertThat(page(99, Marks.NONE, null).list().number()).isEqualTo(3);
        assertThat(page(0, Marks.NONE, null).list().number()).isEqualTo(1);
        assertThat(page(-5, Marks.NONE, null).list().number()).isEqualTo(1);
    }

    /** After the first login the filters can be other ones: the visitor looks for the job, not for the number of the page. */
    @Test
    void theJobJustMarkedIsAlwaysInThePageThatOpens() {
        Marks hidden = hidden(20L);

        assertThat(page(1, hidden, 20L)).satisfies(page -> {
            assertThat(page.list().number()).isEqualTo(2);
            assertThat(page.cards()).extracting(job -> job.card().id()).contains(20L);
        });
        assertThat(page(2, hidden, null).cards()).extracting(job -> job.card().id()).doesNotContain(20L).startsWith(35L).endsWith(10L);
    }

    /**
     * When a filter is chosen, filters.js changes only some parts of the page. A link out of them would keep the filters of before: "Last 7
     * days" was out, and it cancelled the choice.
     */
    @Test
    void everyLinkWithTheFiltersIsInAPartThatChangesWithThem() throws Exception {
        String script = new ClassPathResource("static/filters.js").getContentAsString(StandardCharsets.UTF_8);
        String parts = script.substring(script.indexOf("CHANGES = [") + 11, script.indexOf("];", script.indexOf("CHANGES = [")));
        Document page = Jsoup.parse(mockMvc.perform(get("/?where=CITIES&cities=Berlin&languages=German&days=36500&more=true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page.select("#period a[href*='cities=Berlin']")).hasSize(3);

        for (String id : parts.replace("'", "").split(",")) {
            page.select("#" + id.strip()).remove();
        }

        assertThat(page.select("[href*='cities='], [action*='cities='], input[type=hidden][name=cities]")).isEmpty();
    }

    @Test
    void theLinksKeepThePeriod() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("<strong>60</strong>", "Developer 60", "Developer 36", "Page 1", "\"/?where=EVERYWHERE&amp;page=2\"", "\"/?where=EVERYWHERE&amp;page=3\"", "Next page")))
                .andExpect(content().string(not(containsString("Developer 35")))).andExpect(content().string(not(containsString("Previous page"))));
        mockMvc.perform(get("/?days=36500&page=2"))
                .andExpect(content().string(stringContainsInOrder("Developer 35", "href=\"/?where=EVERYWHERE&amp;days=36500\"", "aria-label=\"Page 2\" aria-current=\"page\"", "href=\"/?where=EVERYWHERE&amp;days=36500&amp;page=3\"")));
        mockMvc.perform(get("/?page=3")).andExpect(content().string(not(containsString("Next page"))));
        mockMvc.perform(get("/?page=two")).andExpect(status().isBadRequest());
    }

    @Test
    void theAddressOfAnOpenJobOpensItsPageOfTheList() throws Exception {
        mockMvc.perform(get("/?job=20")).andExpect(content().string(stringContainsInOrder("<title>Developer 20 - JobFinder</title>",
                "data-job=\"20\" aria-current=\"true\"", "Page 2\" aria-current=\"page\"", "<article class=\"ad\" data-job=\"20\"")));
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("data-job=\"60\" aria-current=\"true\"", "<article class=\"ad\" data-job=\"60\"")));
        // A link sent by somebody else: it opens whatever my filters are
        mockMvc.perform(get("/?job=20").cookie(filters("IT"))).andExpect(content().string(stringContainsInOrder("<strong>0</strong>", "<article class=\"ad\" data-job=\"20\"")));
        mockMvc.perform(get("/?job=999")).andExpect(content().string(stringContainsInOrder("<title>JobFinder - Developer jobs in Europe</title>",
                "The job you were looking for is not here any more", "<article class=\"ad\" data-job=\"60\"")));
        mockMvc.perform(get("/?job=20")).andExpect(content().string(not(containsString("not here any more"))));
    }

    @Test
    void theAdOpensNextToTheListWithoutTheRestOfThePage() throws Exception {
        mockMvc.perform(get("/postings/20/panel?page=2")).andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("<article class=\"ad\" data-job=\"20\"", "Developer 20</h2>", "Apply")))
                .andExpect(content().string(not(containsString("<html")))).andExpect(content().string(not(containsString("How it works"))));
        mockMvc.perform(get("/postings/999/panel")).andExpect(status().isNotFound());
    }

    /** The visitor goes on from where they were. */
    @Test
    void afterAMarkTheNextJobIsOpen() {
        assertThat(page(1, hidden(50L), 50L).open().card().id()).isEqualTo(49L);
        assertThat(page(1, hidden(1L), 1L).open().card().id()).isEqualTo(10L); // it was the last one: the first of its page
    }

    private Cookie filters(String country) throws Exception {
        return mockMvc.perform(post("/filters").with(csrf()).param("where", "COUNTRIES").param("countries", country)).andReturn().getResponse().getCookie("filters");
    }

    private static Marks hidden(Long id) {
        return new Marks(List.of(new MarkedJob(id, SavedJobStatus.HIDDEN, "Developer " + id, "N26", "", false, "")), Map.of());
    }

    @Test
    void withFewJobsThereAreNoPages() throws Exception {
        for (long id = 26; id <= 60; id++) {
            analysisRepository.delete(analysisRepository.findByJobPostingId(id).orElseThrow());
        }
        mockMvc.perform(get("/")).andExpect(content().string(containsString("Developer 1<"))).andExpect(content().string(not(containsString("Pages of the list"))));
    }

    @Test
    void withManyPagesOnlySomeNumbersAreShown() {
        assertThat(numbers(1, 80)).containsExactly(1, 2, 0, 80);
        assertThat(numbers(6, 80)).containsExactly(1, 0, 5, 6, 7, 0, 80);
        assertThat(numbers(80, 80)).containsExactly(1, 0, 79, 80);
        assertThat(numbers(1, 1)).containsExactly(1);
    }

    private static List<Integer> numbers(int number, int pages) {
        return new ResultsPage(new ListAddress(null, number, false, null), FilterSettings.NONE, List.of(), pages, 0, null, false, null, null, Map.of()).getNumbers();
    }

    private List<Long> ids(int number) {
        return page(number, Marks.NONE, null).cards().stream().map(job -> job.card().id()).toList();
    }

    private ResultsPage page(int number, Marks marks, Long justMarked) {
        return service.page(NOW, new ListAddress(null, number, false, null), FilterSettings.NONE, marks, null, justMarked == null ? List.of() : List.of(justMarked));
    }
}
