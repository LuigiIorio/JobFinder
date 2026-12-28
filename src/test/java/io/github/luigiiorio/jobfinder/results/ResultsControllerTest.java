package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
    void showsTheAnalyzedPostingsNewestFirst() throws Exception {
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
                .andExpect(content().string(stringContainsInOrder("AI reads every job ad in full", "<strong>3</strong>", "jobs", "Beta",
                        "The text of this ad has changed", "Changed Developer",
                        "Go Developer", "N26", "Berlin (Germany)", "2+ years", "Kotlin",
                        "Published", "5 Dec 2026", "https://example.com/2", "Java &lt;Developer&gt;")))
                .andExpect(content().string(not(containsString("Waiting Developer"))))
                .andExpect(content().string(not(containsString("waiting for analysis"))))
                .andExpect(content().string(not(containsString("Not stated")))) // only on the page of the job
                .andExpect(content().string(not(containsString("Last 24 hours")))) // always empty while the new jobs are not read
                .andExpect(content().string(not(containsString("Closed Developer"))));
    }

    /** As online until the keys of Google and GitHub are saved. */
    @Test
    void withoutTheKeysOfTheLoginApplyStillOpensTheAd() throws Exception {
        JobPosting posting = save("1", "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        for (String page : List.of("/", "/postings/" + posting.getId())) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder("href=\"https://example.com/1\"", ">Apply</a>")))
                    .andExpect(content().string(not(containsString("to keep track")))).andExpect(content().string(not(containsString(">Hide<"))));
        }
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
    void theOtherLanguagesAreInAMenuUnlessTheyAreChosen() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("Languages I speak",
                ">English<", ">German<", ">French<", ">Spanish<", ">Italian<", ">Dutch<", "More languages", ">Polish<", ">Swedish<")));

        Cookie polish = mockMvc.perform(post("/filters").with(csrf()).param("languages", "English", "Polish")).andReturn().getResponse().getCookie("filters");
        String page = mockMvc.perform(get("/").cookie(polish)).andExpect(content().string(stringContainsInOrder(">Dutch<", ">Polish<", "More languages", ">Swedish<")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).containsOnlyOnce("value=\"Polish\"");
    }

    @Test
    void eachBrowserKeepsItsOwnFilters() throws Exception {
        analyzed(save("1", "Berlin Developer", "2026-12-01T10:00:00Z")); // 2+ years, no languages

        Cookie mine = mockMvc.perform(post("/filters").with(csrf()).param("where", "CITIES").param("cities", "Berlin", "Atlantis").param("countries", "IT")
                        .param("locationMode", "WEAK").param("minYears", "").param("maxYears", "3").param("yearsMode", "STRICT")
                        .param("levels", "JUNIOR", "MID").param("languages", "English").param("relocationMode", "STRICT"))
                .andExpect(redirectedUrl("/"))
                .andExpect(cookie().httpOnly("filters", true)).andExpect(cookie().secure("filters", false))
                .andReturn().getResponse().getCookie("filters");
        assertThat(mine.getMaxAge()).isEqualTo(365 * 24 * 3600);

        mockMvc.perform(get("/").cookie(mine)).andExpect(content().string(stringContainsInOrder("<strong>0</strong>", "of", "1", "match your filters",
                "Berlin, or only the country · At most 3 years · Junior, Mid · English · Relocation possible<", "hidden only because", "<strong>1</strong>", "not say", "if you can move there for the job", "No job matches your filters")));
        // Another visitor, with another browser: nothing of mine
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("<strong>1</strong>",
                "All countries", "Berlin Developer")));
    }

    @Test
    void anOldLinkWithAModeForLevelAndLanguagesStillWorks() throws Exception {
        analyzed(save("1", "Berlin Developer", "2026-12-01T10:00:00Z")); // no level, no languages

        Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("levels", "JUNIOR").param("levelMode", "OFF")
                        .param("languages", "English").param("languagesMode", "STRICT"))
                .andExpect(redirectedUrl("/")).andReturn().getResponse().getCookie("filters");
        mockMvc.perform(get("/").param("levelMode", "STRICT").param("languagesMode", "OFF").cookie(filters))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("All countries · Junior · English<", "Berlin Developer")))
                .andExpect(content().string(not(containsString("levelMode"))))
                .andExpect(content().string(not(containsString("languagesMode"))));
    }

    @Test
    void onHttpsTheFiltersNeverTravelWithoutEncryption() throws Exception {
        mockMvc.perform(post("/filters").with(csrf()).secure(true)).andExpect(cookie().secure("filters", true));
    }

    @Test
    void doesNotSaveAnImpossibleRangeOfYears() throws Exception {
        mockMvc.perform(post("/filters").with(csrf()).param("where", "EVERYWHERE").param("locationMode", "STRICT")
                        .param("minYears", "5").param("maxYears", "3").param("yearsMode", "WEAK").param("relocationMode", "OFF"))
                .andExpect(redirectedUrl("/?filterError")).andExpect(cookie().doesNotExist("filters"));

        mockMvc.perform(get("/").param("filterError", ""))
                .andExpect(content().string(containsString("Filters not saved")));
    }

    @Test
    void thePageOfAPostingSaysHowItMatchesAndShowsTheAdWithoutScripts() throws Exception {
        Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("maxYears", "3").param("languages", "English"))
                .andReturn().getResponse().getCookie("filters");
        JobPosting posting = jobPostingRepository.save(new JobPosting(n26(), "1", text("1", "Go <Developer>",
                "<h2>About</h2><p onclick=\"x()\">Good <b>job</b></p><script>alert(1)</script><img src=\"x\">",
                "2026-12-01T10:00:00Z"), NOW));
        analyzed(posting, "A1", "A2", "A3", "A4", "A5", "A6", "A7");

        mockMvc.perform(get("/postings/" + posting.getId()).cookie(filters))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("noindex", "Go &lt;Developer&gt;",
                        "Location", "All countries", "Berlin (Germany)", "No filter",
                        "Experience", "At most 3 years, or not stated", "2+ years", "Stated:", "Matches",
                        "Level", "Not stated", "No filter",
                        "Languages", "English", "Not stated",
                        "The ad does not say the languages: shown anyway",
                        "A7", "Original ad", "<p>Good <b>job</b></p>")))
                .andExpect(content().string(not(containsString("alert(1)"))))
                .andExpect(content().string(not(containsString("<img"))));
        mockMvc.perform(get("/")).andExpect(content().string(containsString("href=\"/postings/" + posting.getId() + "\"")));
    }

    @Test
    void withoutFiltersThePageOfAPostingOnlySaysWhatIsInTheAd() throws Exception {
        JobPosting posting = save("1", "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        mockMvc.perform(get("/postings/" + posting.getId()))
                .andExpect(content().string(stringContainsInOrder("What the ad says", "Experience", "2+ years", "Stated:")))
                .andExpect(content().string(not(containsString("You asked")))).andExpect(content().string(not(containsString("No filter"))));
    }

    /** Or a job shown by the filter would say "Does not match" on its page. */
    @Test
    void thePageOfAPostingHasTheSameLevelAsItsCard() throws Exception {
        JobPosting berlin = save("1", "Go Developer", "2026-12-01T10:00:00Z");
        analyzed(berlin, Seniority.MID, "Go");
        analyzed(save("2", "Go Developer", "2026-12-02T10:00:00Z"), Seniority.SENIOR, "Go");
        Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("levels", "SENIOR")).andReturn().getResponse().getCookie("filters");

        mockMvc.perform(get("/").cookie(filters)).andExpect(content().string(stringContainsInOrder("2 places", "Senior", "/postings/" + berlin.getId())));
        mockMvc.perform(get("/postings/" + berlin.getId()).cookie(filters)).andExpect(content().string(
                stringContainsInOrder("Level", "Senior", "Senior", "the same job in its other places", "Matches")));
    }

    /** What a visitor sees after a wrong address. MockMvc does not go there on its own. */
    @Test
    void anErrorHasAPageOfTheSite() throws Exception {
        for (var error : Map.of(404, "This page does not exist", 400, "This page cannot be opened", 500, "Something went wrong").entrySet()) {
            mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, error.getKey()))
                    .andExpect(status().is(error.getKey()))
                    .andExpect(content().string(stringContainsInOrder("href=\"/how-jobfinder-works\"", error.getValue(), "See all the jobs", "Made by")));
        }
    }

    @Test
    void aSharedLinkHasATitleADescriptionAndAPicture() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("<title>JobFinder - Developer jobs in Europe</title>",
                "name=\"description\"", "og:image", "https://jobfinderfordevs.com/preview.png", "favicon")));
        for (String file : List.of("/favicon.ico", "/favicon.svg", "/apple-touch-icon.png", "/preview.png")) {
            mockMvc.perform(get(file)).andExpect(status().isOk());
        }
    }

    @Test
    void aPostingThatWasNotAnalyzedHasNoPage() throws Exception {
        mockMvc.perform(get("/postings/" + save("1", "Waiting Developer", "2026-12-01T10:00:00Z").getId()))
                .andExpect(status().isNotFound());
    }

    /** The README links to the page of a real ad, which one day will be closed. */
    @Test
    void aClosedPostingKeepsItsPageAndSaysThatItIsClosed() throws Exception {
        JobPosting closed = save("1", "Closed Developer", "2026-12-01T10:00:00Z");
        analyzed(closed);
        closed.close(NOW);
        jobPostingRepository.save(closed);

        mockMvc.perform(get("/postings/" + closed.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("Closed Developer", "no longer on the company site")));
    }

    @Test
    void explainsHowTheAppWorksAndSaysThatItIsABeta() throws Exception {
        String link = "href=\"/how-jobfinder-works\"";
        JobPosting posting = save("1", "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder(link, "href=\"/how-jobfinder-works#filters\"")));
        mockMvc.perform(get("/postings/" + posting.getId())).andExpect(content().string(containsString(link)));

        mockMvc.perform(get("/how-jobfinder-works"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("Beta", "the AI has not read them all yet", "07:00 and 19:00",
                        "Stated", "Inferred", "Not stated", "id=\"filters\"",
                        "Location", "Years", "Relocation", "Level:", "Languages:")));
    }

    @Test
    void theContactPageIsLinkedAtTheTopOfEveryPage() throws Exception {
        JobPosting posting = save("1", "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        for (String page : List.of("/", "/postings/" + posting.getId(), "/how-jobfinder-works", "/contact")) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder("href=\"/contact\"", "Made by", "https://github.com/LuigiIorio/JobFinder\"")));
        }

        mockMvc.perform(get("/contact"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("mailto:luigi.iorio.dev@gmail.com",
                        "https://www.linkedin.com/in/luigiiorio/", "https://github.com/LuigiIorio")));
    }

    @Test
    void saysThatThereIsNothingToShowYet() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(containsString("No jobs to show yet")));
        mockMvc.perform(get("/jobfinder.css")).andExpect(status().isOk());
    }

    @Test
    void saysWhenTheWorkModeComesFromTheJobBoard() throws Exception {
        JobPosting silent = save("1", "Silent Developer", "2026-12-01T10:00:00Z");
        JobPosting hybrid = jobPostingRepository.save(new JobPosting(n26(), "2", new PostingContent("Hybrid Developer", "Berlin",
                "<p>Text</p>", "https://example.com/2", Instant.parse("2026-12-02T10:00:00Z"), WorkMode.HYBRID), NOW));
        analyzed(silent);
        analyzed(hybrid);
        String note = "The text of the ad does not say the work mode";

        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("Hybrid Developer", "<dd>Hybrid</dd>", "Silent Developer")));
        mockMvc.perform(get("/postings/" + hybrid.getId())).andExpect(content().string(stringContainsInOrder("<dd>Hybrid</dd>", note)));
        mockMvc.perform(get("/postings/" + silent.getId())).andExpect(content().string(not(containsString(note))));
    }

    @Test
    void showsOnlyTheFirstSixTechnologies() throws Exception {
        analyzed(save("1", "Six Developer", "2026-12-01T10:00:00Z"), "A1", "A2", "A3", "A4", "A5", "A6");
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder("A1", "A6")))
                .andExpect(content().string(not(containsString("more in the ad"))));

        analyzed(save("2", "Eight Developer", "2026-12-02T10:00:00Z"), "B1", "B2", "B3", "B4", "B5", "B6", "B7", "B8");
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder("B1", "B6", "2 more in the ad", "+2")))
                .andExpect(content().string(not(containsString("B7"))));
    }

    private JobPosting save(String id, String title, String publishedAt) {
        return jobPostingRepository.save(new JobPosting(n26(), id, text(id, title, "<p>Text</p>", publishedAt), NOW));
    }

    private Company n26() {
        return companyRepository.findAll().stream()
                .filter(company -> company.getBoardSlug().equals("n26")).findFirst().orElseThrow();
    }

    private static PostingContent text(String id, String title, String description, String publishedAt) {
        return new PostingContent(title, "Berlin", description, "https://example.com/" + id, Instant.parse(publishedAt), null);
    }

    private void analyzed(JobPosting posting) {
        analyzed(posting, "Kotlin");
    }

    private void analyzed(JobPosting posting, String... techStack) {
        analyzed(posting, null, techStack);
    }

    private void analyzed(JobPosting posting, Seniority level, String... techStack) {
        Analysis analysis = new Analysis(posting);
        analysis.update(new Facts(true, List.of("DE"), List.of("Berlin"), 2, level, List.of(), null, null, null,
                List.of(techStack), Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, "2+ years"))), "claude-opus-5-6", NOW);
        analysisRepository.save(analysis);
        posting.analysisDone();
        jobPostingRepository.save(posting);
    }
}
