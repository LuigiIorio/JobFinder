package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Runs the comparison on a real PostgreSQL, with fake answers of Claude. */
@SpringBootTest(properties = "jobfinder.analysis.daily-limit=10")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ModelComparisonTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");
    private static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);

    @Autowired
    ModelComparison modelComparison;

    @Autowired
    ModelReadingRepository modelReadingRepository;

    @Autowired
    QualityPostingRepository qualityPostingRepository;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        modelReadingRepository.deleteAll();
        qualityPostingRepository.deleteAll();
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void theModelsReadTheSamePostingsAndTheAnswersStayApart() throws Exception {
        save("1");
        save("2");
        saveOutsideTheCheck("3");
        answers(ClaudeModel.OPUS, TestAnswers.good());
        answers(ClaudeModel.SONNET, TestAnswers.withMadeUpSentence());

        mockMvc.perform(post("/analysis/comparison").param("models", "SONNET,OPUS").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.postings").value(2))
                .andExpect(jsonPath("$.stopped").isEmpty())
                .andExpect(jsonPath("$.models.OPUS.read").value(2))
                .andExpect(jsonPath("$.models.OPUS.unusable").value(0))
                .andExpect(jsonPath("$.models.OPUS.dollars").value(0.0444))
                .andExpect(jsonPath("$.models.SONNET.unusable").value(2));

        List<ModelReading> readings = modelReadingRepository.findAll();
        assertThat(readings).hasSize(4);
        assertThat(readings).filteredOn(reading -> reading.getModel().equals("claude-opus-5-6"))
                .hasSize(2).allSatisfy(reading -> {
                    assertThat(reading.getFacts().minYears()).isEqualTo(2);
                    assertThat(reading.getFacts().origins().get(Fact.MIN_YEARS).evidence())
                            .isEqualTo("2+ years of experience with Java");
                });
        assertThat(readings).filteredOn(reading -> reading.getModel().equals("claude-sonnet-5-6"))
                .hasSize(2).allSatisfy(reading -> assertThat(reading.getProblem()).contains("5+ years"));

        // The real analysis has not started
        assertThat(analysisRepository.count()).isZero();
        assertThat(jobPostingRepository.findAll()).allSatisfy(posting -> {
            assertThat(posting.getAnalysisStatus()).isEqualTo(AnalysisStatus.WAITING);
            assertThat(posting.getAnalysisAttempts()).isZero();
        });
    }

    @Test
    void theCheckKeepsTheOldTextWhenThePostingChanges() {
        save("1");
        JobPosting posting = jobPostingRepository.findAll().getFirst();
        posting.refresh(new PostingContent("Sales Manager", "London", "<p>All new.</p>", "https://example.com/1", NOW, null), NOW);
        jobPostingRepository.save(posting);
        answers(ClaudeModel.OPUS, TestAnswers.good());

        // The sentences of the old text are still found
        assertThat(modelComparison.compare(Set.of(ClaudeModel.OPUS)).models().get(ClaudeModel.OPUS).unusable()).isZero();
        assertThat(modelReadingRepository.count()).isEqualTo(1);
    }

    @Test
    void answersAlreadySavedAreNotPaidAgain() {
        save("1");
        Set<ClaudeModel> all = Set.of(ClaudeModel.values());
        answers(ClaudeModel.OPUS, TestAnswers.good());
        answers(ClaudeModel.SONNET, TestAnswers.good());
        when(claudeClient.read(any(), eq(ClaudeModel.HAIKU)))
                .thenThrow(new ClaudeUnavailableException(new RuntimeException("busy")))
                .thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, USAGE));

        assertThat(modelComparison.compare(all).models().get(ClaudeModel.HAIKU).noAnswer()).isEqualTo(1);
        modelComparison.compare(all);

        assertThat(modelReadingRepository.findAll()).hasSize(3);
        verify(claudeClient, times(1)).read(any(), eq(ClaudeModel.OPUS));
        verify(claudeClient, times(2)).read(any(), eq(ClaudeModel.HAIKU));
    }

    @Test
    void theComparisonCountsForTheDailyLimit() {
        for (int i = 1; i <= 4; i++) {
            save("" + i);
        }
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, USAGE));

        ModelComparison.Result result = modelComparison.compare(Set.of(ClaudeModel.values()));

        // Three postings are 9 answers: the tenth would leave the fourth posting read by one model only
        assertThat(result.postings()).isEqualTo(3);
        assertThat(result.stopped()).isEqualTo("daily limit of 10 reached");
        assertThat(analysisDayRepository.findAll()).singleElement()
                .extracting(AnalysisDay::getPaidAnswers).isEqualTo(9);
    }

    @Test
    void theComparisonStopsWhenClaudeDoesNotAnswer() {
        save("1");
        save("2");
        when(claudeClient.read(any(), any())).thenThrow(new ClaudeUnavailableException(new RuntimeException("no key")));

        assertThat(modelComparison.compare(Set.of(ClaudeModel.values())).stopped()).isEqualTo("Claude does not answer");

        verify(claudeClient, times(3)).read(any(), any());
        assertThat(modelReadingRepository.count()).isZero();
    }

    private void answers(ClaudeModel model, PostingAnswer facts) {
        when(claudeClient.read(any(), eq(model))).thenReturn(new ClaudeClient.Answer(facts, null, USAGE));
    }

    private void save(String id) {
        qualityPostingRepository.save(new QualityPosting(saveOutsideTheCheck(id), NOW));
    }

    private JobPosting saveOutsideTheCheck(String id) {
        return jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), id,
                new PostingContent("Backend Developer", "Berlin, Germany", TestAnswers.AD, "https://example.com/" + id,
                        NOW, null), NOW));
    }
}
