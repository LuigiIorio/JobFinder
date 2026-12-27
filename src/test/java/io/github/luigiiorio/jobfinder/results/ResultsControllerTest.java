package io.github.luigiiorio.jobfinder.results;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** The home page on a real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ResultsControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void showsTheAnalyzedPostingsNewestFirstAndCountsTheOthers() throws Exception {
        analyzed(save("1", "Java <Developer>", "2026-12-01T10:00:00Z"));
        analyzed(save("2", "Go Developer", "2026-12-05T10:00:00Z"));
        save("3", "Waiting Developer", "2026-12-06T10:00:00Z");

        JobPosting closed = save("4", "Closed Developer", "2026-12-07T10:00:00Z");
        analyzed(closed);
        closed.close(NOW);
        jobPostingRepository.save(closed);

        JobPosting changed = save("5", "Changed Developer", "2026-12-08T10:00:00Z");
        analyzed(changed);
        changed.refresh(text("5", "Changed Developer", "A new text", "2026-12-08T10:00:00Z"), NOW);
        jobPostingRepository.save(changed);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("<strong>3</strong>", "jobs",
                        "<strong>1</strong>", "posting", "waiting for analysis",
                        "The text of this ad has changed", "Changed Developer",
                        "https://example.com/2", "Go Developer", "N26", "Berlin (Germany)", "2+ years", "Not stated", "Kotlin",
                        "Published", "5 Dec 2026", "Java &lt;Developer&gt;")))
                .andExpect(content().string(not(containsString("Waiting Developer"))))
                .andExpect(content().string(not(containsString("Closed Developer"))));
    }

    @Test
    void canShowOnlyTheNewJobs() throws Exception {
        analyzed(save("1", "Old Developer", "2020-01-01T10:00:00Z"));
        analyzed(save("2", "New Developer", Instant.now().minusSeconds(3600).toString()));

        mockMvc.perform(get("/").param("days", "7"))
                .andExpect(content().string(containsString("New Developer")))
                .andExpect(content().string(containsString("<a href=\"/?days=7\" aria-current=\"page\">Last 7 days</a>")))
                .andExpect(content().string(not(containsString("Old Developer"))));
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder("New Developer", "Old Developer")));
    }

    @Test
    void saysThatThereIsNothingToShowYet() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(containsString("No jobs to show yet")));
        mockMvc.perform(get("/jobfinder.css")).andExpect(status().isOk());
    }

    private JobPosting save(String id, String title, String publishedAt) {
        return jobPostingRepository.save(new JobPosting(companyRepository.findAll().stream()
                .filter(company -> company.getBoardSlug().equals("n26")).findFirst().orElseThrow(),
                id, text(id, title, "<p>Text</p>", publishedAt), NOW));
    }

    private static PostingContent text(String id, String title, String description, String publishedAt) {
        return new PostingContent(title, "Berlin", description, "https://example.com/" + id, Instant.parse(publishedAt));
    }

    private void analyzed(JobPosting posting) {
        Analysis analysis = new Analysis(posting);
        analysis.update(new Facts(true, List.of("DE"), List.of("Berlin"), 2, null, List.of(), null, null, null,
                List.of("Kotlin"), Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, "2+ years"))), "claude-opus-5-6", NOW);
        analysisRepository.save(analysis);
        posting.analysisDone();
        jobPostingRepository.save(posting);
    }
}
