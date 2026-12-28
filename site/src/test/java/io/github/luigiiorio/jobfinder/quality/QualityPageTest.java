package io.github.luigiiorio.jobfinder.quality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Instructions;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.QualityPosting;
import io.github.luigiiorio.jobfinder.analysis.QualityPostingRepository;
import io.github.luigiiorio.jobfinder.analysis.QualityReader;
import io.github.luigiiorio.jobfinder.analysis.QualityReading;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The page where I judge the ads, on a real PostgreSQL, with fake answers of Claude. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QualityPageTest {

    private static final Instant NOW = Instant.parse("2026-12-27T18:00:00Z");
    private static final String EVIDENCE = "At least 4 years with Java";
    private static final String ALL_THE_ANSWERS = """
            {"SOFTWARE_DEVELOPER": ["true"], "COUNTRIES": ["DE", "EU"], "CITIES": ["Berlin"], "WORK_MODE": [],
             "MIN_YEARS": ["4"], "SENIORITY": ["MID"], "LANGUAGES": ["English"], "RESIDENCE": []}""";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    QualityJudgmentRepository qualityJudgmentRepository;

    @Autowired
    QualityPostingRepository qualityPostingRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @MockitoBean
    QualityReader qualityReader;

    private final Map<Long, QualityReading> readings = new HashMap<>();

    @BeforeEach
    void fivePostings() {
        emptyDatabase();
        for (int i = 1; i <= 5; i++) {
            JobPosting posting = jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), "" + i,
                    new PostingContent("Backend Developer " + i, "Berlin, Germany", "<p>" + EVIDENCE + "</p><script>alert(1)</script>",
                            "https://example.com/" + i, NOW, null), NOW));
            Long id = qualityPostingRepository.save(new QualityPosting(posting, NOW)).getId();
            readings.put(id, new QualityReading(id, "a-model", "a-hash", facts(), null, new BigDecimal("0.02"), NOW));
        }
        when(qualityReader.readings()).thenReturn(readings);
    }

    @AfterEach
    void emptyDatabase() {
        qualityJudgmentRepository.deleteAll();
        qualityPostingRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void thePageShowsTheAdAndWhatClaudeSays() throws Exception {
        page(1).andExpect(status().isOk())
                .andExpect(content().string(containsString("Backend Developer 1")))
                .andExpect(content().string(containsString("data-copied=\"" + EVIDENCE + "\"")))
                .andExpect(content().string(containsString("Claude has read 5 of 5, 0.10 dollars")))
                .andExpect(content().string(not(containsString("alert(1)"))));
        assertThat(chosen(1)).containsExactly("true", "DE", "Berlin", "", "4", "SENIOR", "English", "");
    }

    @Test
    void oneAdInFiveDoesNotShowWhatClaudeSays() throws Exception {
        page(5).andExpect(status().isOk())
                .andExpect(content().string(containsString("the answers of Claude are hidden")))
                .andExpect(content().string(not(containsString("data-copied"))))
                .andExpect(content().string(not(containsString("The ad says:"))));
        assertThat(chosen(5)).isEmpty();
    }

    @Test
    void myAnswersAreSavedAndWinOverTheOnesOfClaude() throws Exception {
        judge(1, "{\"SENIORITY\": [\"MID\"]}").andExpect(status().isNoContent());
        judge(1, "{\"SENIORITY\": [\"JUNIOR\"]}").andExpect(status().isNoContent());

        assertThat(chosen(1)).containsExactly("true", "DE", "Berlin", "", "4", "JUNIOR", "English", "");
        assertThat(qualityJudgmentRepository.findAll()).singleElement().satisfies(judgment -> {
            assertThat(judgment.getFact()).isEqualTo(JudgedFact.SENIORITY);
            assertThat(judgment.getAnswer()).containsExactly("JUNIOR");
            assertThat(judgment.sawClaude()).isTrue();
        });
    }

    @Test
    void theCheckStartsAgainFromTheFirstUnfinishedAd() throws Exception {
        mockMvc.perform(get("/quality-check")).andExpect(redirectedUrl("/quality-check/1"));
        judge(1, ALL_THE_ANSWERS).andExpect(status().isNoContent());
        judge(2, "{\"SENIORITY\": [\"MID\"]}").andExpect(status().isNoContent());

        mockMvc.perform(get("/quality-check")).andExpect(redirectedUrl("/quality-check/2"));
        page(2).andExpect(content().string(containsString("1 done")));
    }

    /** In round 1 Claude has read only the odd ads. */
    @Test
    void theAdsNotReadYetAreLeftForLater() throws Exception {
        List<Long> ids = qualityPostingRepository.findAllByOrderById().stream().map(QualityPosting::getId).toList();
        readings.keySet().retainAll(List.of(ids.get(0), ids.get(2)));
        judge(1, ALL_THE_ANSWERS).andExpect(status().isNoContent());
    
        mockMvc.perform(get("/quality-check")).andExpect(redirectedUrl("/quality-check/3"));
        page(1).andExpect(content().string(not(containsString("thank you"))));
    
        judge(3, ALL_THE_ANSWERS).andExpect(status().isNoContent());
        page(1).andExpect(content().string(containsString("All the ads Claude has read are done")));
    }
    
    @Test
    void theRulesAreTheOnesOfClaudeWordForWord() throws Exception {
        assertThat(Jsoup.parse(page(1).andReturn().getResponse().getContentAsString()).select(".rule").eachText())
                .containsExactlyElementsOf(Stream.of(Fact.SOFTWARE_DEVELOPER, Fact.PLACE, Fact.WORK_MODE, Fact.MIN_YEARS,
                        Fact.SENIORITY, Fact.LANGUAGES, Fact.RESIDENCE).map(Instructions::ruleOf).toList());
    }
    
    @Test
    void theAnswersGivenWithoutClaudeAreMarked() throws Exception {
        judge(5, ALL_THE_ANSWERS).andExpect(status().isNoContent());

        assertThat(qualityJudgmentRepository.findAll()).hasSize(8).noneMatch(QualityJudgment::sawClaude);
        assertThat(chosen(5)).containsExactly("true", "EU", "DE", "Berlin", "", "4", "MID", "English", "");
    }

    /** Without the reading I would judge it without help, and it would not be one of the ads chosen for that. */
    @Test
    void anAdNotReadYetCannotBeJudged() throws Exception {
        readings.clear();

        page(1).andExpect(content().string(containsString("Claude has not read this ad yet.")))
                .andExpect(content().string(not(containsString("data-fact"))));
    }

    @Test
    void wrongAnswersAndWrongNumbersAreRefused() throws Exception {
        judge(1, "{\"COUNTRIES\": [\"Germany\"]}").andExpect(status().isBadRequest());
        judge(1, "{\"SENIORITY\": [\"MID\", \"SENIOR\"]}").andExpect(status().isBadRequest());
        judge(1, "{\"MIN_YEARS\": [\"many\"]}").andExpect(status().isBadRequest());
        judge(1, "{\"SALARY\": [\"1000\"]}").andExpect(status().isBadRequest());
        judge(6, ALL_THE_ANSWERS).andExpect(status().isNotFound());
        page(6).andExpect(status().isNotFound());

        assertThat(qualityJudgmentRepository.count()).isZero();
    }

    private ResultActions page(int number) throws Exception {
        return mockMvc.perform(get("/quality-check/" + number));
    }

    private ResultActions judge(int number, String answers) throws Exception {
        return mockMvc.perform(post("/quality-check/judgments/" + number).contentType(MediaType.APPLICATION_JSON).content(answers));
    }

    /** The values of the pressed buttons, from the top to the bottom of the page. "" is "Not stated". */
    private List<String> chosen(int number) throws Exception {
        return Jsoup.parse(page(number).andReturn().getResponse().getContentAsString())
                .select("button[aria-pressed=true]").eachAttr("value");
    }

    private static Facts facts() {
        return new Facts(true, List.of("DE"), List.of("Berlin"), 4, Seniority.SENIOR, List.of("English"), null, null, null,
                List.of("Java"), Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, EVIDENCE),
                Fact.SENIORITY, new Origin(Origin.Source.INFERRED, "Leads the design of the system.")));
    }
}
