package io.github.luigiiorio.jobfinder.posting;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** GET /jobs on a real PostgreSQL. Companies come from migration V2. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class JobControllerTest {

    private static final Instant SEEN = Instant.parse("2026-12-10T05:00:10Z");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @BeforeEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
    }

    @Test
    void showsOnlyOpenPostingsNewestFirst() throws Exception {
        save("1", "Java Developer", "2026-12-01T10:00:00Z", false);
        save("2", "Go Developer", "2026-12-05T10:00:00Z", false);
        save("3", "Kotlin Developer", "2026-12-06T10:00:00Z", true);

        mockMvc.perform(get("/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Go Developer", "Java Developer")))
                .andExpect(jsonPath("$[0].company").value("N26"))
                .andExpect(jsonPath("$[0].location").value("Berlin"))
                .andExpect(jsonPath("$[0].url").value("https://example.com/2"))
                .andExpect(jsonPath("$[0].publishedAt").value("2026-12-05T10:00:00Z"))
                .andExpect(jsonPath("$[0].lastSeenAt").value("2026-12-10T05:00:10Z"));
    }

    private void save(String id, String title, String publishedAt, boolean closed) {
        Company n26 = companyRepository.findAll().stream()
                .filter(company -> company.getBoardSlug().equals("n26"))
                .findFirst()
                .orElseThrow();
        PostingContent content = new PostingContent(title, "Berlin", "<p>We build things.</p>",
                "https://example.com/" + id, Instant.parse(publishedAt), null);
        JobPosting posting = new JobPosting(n26, id, content, SEEN);
        if (closed) {
            posting.close(SEEN);
        }
        jobPostingRepository.save(posting);
    }
}
