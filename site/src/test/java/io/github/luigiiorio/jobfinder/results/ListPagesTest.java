package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
        assertThat(page(99, Marks.NONE, null).number()).isEqualTo(3);
        assertThat(page(0, Marks.NONE, null).number()).isEqualTo(1);
        assertThat(page(-5, Marks.NONE, null).number()).isEqualTo(1);
    }

    /** After the first login the filters can be other ones: the visitor looks for the job, not for the number of the page. */
    @Test
    void theJobJustMarkedIsAlwaysInThePageThatOpens() {
        Marks hidden = new Marks(List.of(new MarkedJob(20L, SavedJobStatus.HIDDEN, "Developer 20", "N26", "", false, "")), Map.of());

        assertThat(page(1, hidden, 20L)).satisfies(page -> {
            assertThat(page.number()).isEqualTo(2);
            assertThat(page.cards()).extracting(job -> job.card().id()).contains(20L);
        });
        assertThat(page(2, hidden, null).cards()).extracting(job -> job.card().id()).doesNotContain(20L).startsWith(35L).endsWith(10L);
    }

    @Test
    void theLinksKeepThePeriodAndOpenWhereTheJobsStart() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("<strong>60</strong>", "id=\"jobs\"", "Developer 60", "Developer 36",
                        "Page 1", "/?page=2#jobs", "/?page=3#jobs", ">Next</a>")))
                .andExpect(content().string(not(containsString("Developer 35")))).andExpect(content().string(not(containsString(">Previous<"))));
        mockMvc.perform(get("/?days=36500&page=2"))
                .andExpect(content().string(stringContainsInOrder("Developer 35", "href=\"/?days=36500#jobs\">Previous</a>",
                        "aria-label=\"Page 2\" aria-current=\"page\"", "href=\"/?days=36500&amp;page=3#jobs\">Next</a>")));
        mockMvc.perform(get("/?page=3")).andExpect(content().string(not(containsString(">Next<"))));
        mockMvc.perform(get("/?page=two")).andExpect(status().isBadRequest());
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
        return new ResultsPage(null, new FilterSettings(), List.of(), List.of(), number, pages, 0, 0, null, null).getNumbers();
    }

    private List<Long> ids(int number) {
        return page(number, Marks.NONE, null).cards().stream().map(job -> job.card().id()).toList();
    }

    private ResultsPage page(int number, Marks marks, Long justMarked) {
        return service.page(NOW, null, number, new FilterSettings(), marks, justMarked);
    }
}
