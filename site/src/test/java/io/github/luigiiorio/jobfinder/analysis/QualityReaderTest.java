package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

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

/** The reading of the quality check on a real PostgreSQL, with fake answers of Claude: the money is what matters here. */
@SpringBootTest(properties = "jobfinder.analysis.daily-limit=3")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QualityReaderTest {

    private static final Instant NOW = Instant.parse("2026-12-27T18:00:00Z");
    private static final BigDecimal A_LOT = new BigDecimal("10");
    /** Read by Opus it costs 0.0222 dollars. */
    private static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);

    @Autowired
    QualityReader qualityReader;

    @Autowired
    QualityReadingRepository qualityReadingRepository;

    @Autowired
    QualityPostingRepository qualityPostingRepository;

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
        qualityReadingRepository.deleteAll();
        qualityPostingRepository.deleteAll();
        jobPostingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void everyPostingIsReadAndPaidOnlyOnce() {
        save(2);
        claudeSays(TestAnswers.good());

        assertThat(qualityReader.readMissing(A_LOT, 50, null)).isEqualTo(new QualityReader.Result(2, 2, new BigDecimal("0.044400"), null));
        assertThat(qualityReader.readMissing(A_LOT, 50, null)).isEqualTo(new QualityReader.Result(2, 2, new BigDecimal("0.044400"), null));

        verify(claudeClient, times(2)).read(any(), eq(ClaudeModel.OPUS));
        assertThat(qualityReader.readings()).hasSize(2).allSatisfy((id, reading) -> {
            assertThat(reading.getFacts().minYears()).isEqualTo(2);
            assertThat(reading.getFacts().origins().get(Fact.MIN_YEARS).evidence()).isEqualTo("2+ years of experience with Java");
        });
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getAnalysisStatus).containsOnly(AnalysisStatus.WAITING);
    }

    /** With 0.10 dollars: after two readings 0.0444 are spent, and a third one could be expensive. */
    @Test
    void itStopsBeforeTheMaximumAndNotAfter() {
        save(5);
        claudeSays(TestAnswers.good());

        QualityReader.Result result = qualityReader.readMissing(new BigDecimal("0.10"), 50, null);

        assertThat(result.read()).isEqualTo(2);
        assertThat(result.dollars()).isLessThan(new BigDecimal("0.10"));
        assertThat(result.stopped()).contains("0.10 dollars");
        // Asking again does not start from zero: the money already spent counts
        assertThat(qualityReader.readMissing(new BigDecimal("0.10"), 50, null).read()).isEqualTo(2);
        verify(claudeClient, times(2)).read(any(), any());
    }

    /** The odd ads first. The even ones wait for the corrected instructions. */
    @Test
    void oneRoundReadsOnlyItsAds() throws Exception {
        save(5);
        claudeSays(TestAnswers.good());
        List<Long> ids = qualityPostingRepository.findAllByOrderById().stream().map(QualityPosting::getId).toList();
    
        QualityReader.Result result = qualityReader.readMissing(A_LOT, 50, 1);
    
        assertThat(result.read()).isEqualTo(3);
        assertThat(result.postings()).isEqualTo(3);
        assertThat(qualityReader.readings()).containsOnlyKeys(ids.get(0), ids.get(2), ids.get(4));
        mockMvc.perform(post("/quality-check/readings?maxDollars=10&round=3").with(httpBasic("admin", "local"))).andExpect(status().isBadRequest());
        assertThat(qualityReader.readMissing(A_LOT, 50, 2).read()).isEqualTo(2);
        verify(claudeClient, times(5)).read(any(), any());
    }
    
    @Test
    void itCountsForTheDailyLimit() throws Exception {
        save(5);
        claudeSays(TestAnswers.good());

        mockMvc.perform(post("/quality-check/readings?maxDollars=10").with(httpBasic("admin", "local"))).andExpect(status().isNoContent());

        assertThat(qualityReadingRepository.count()).isEqualTo(3);
        assertThat(analysisDayRepository.findAll()).singleElement().extracting(AnalysisDay::getPaidAnswers).isEqualTo(3);
    }

    @Test
    void anAnswerThatCannotBeUsedIsSavedAndPaid() {
        save(1);
        claudeSays(TestAnswers.withMadeUpSentence());

        assertThat(qualityReader.readMissing(A_LOT, 50, null).dollars()).isEqualByComparingTo("0.0222");

        assertThat(qualityReader.readings().values()).singleElement().satisfies(reading -> {
            assertThat(reading.getFacts()).isNull();
            assertThat(reading.getProblem()).isNotBlank();
        });
    }

    @Test
    void itStopsWhenClaudeDoesNotAnswer() {
        save(3);
        when(claudeClient.read(any(), any())).thenThrow(new ClaudeUnavailableException(new RuntimeException("no credit")));

        assertThat(qualityReader.readMissing(A_LOT, 50, null).stopped()).isEqualTo("Claude does not answer: no credit");

        verify(claudeClient, times(1)).read(any(), any());
        assertThat(qualityReadingRepository.count()).isZero();
        assertThat(analysisDayRepository.count()).isZero();
    }

    @Test
    void readingAsksForThePasswordAndForAMaximum() throws Exception {
        save(1);

        mockMvc.perform(post("/quality-check/readings?maxDollars=10")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/quality-check/readings").with(httpBasic("admin", "local"))).andExpect(status().isBadRequest());

        verify(claudeClient, times(0)).read(any(), any());
    }

    private void claudeSays(PostingAnswer answer) {
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(answer, null, USAGE));
    }

    private void save(int postings) {
        for (int i = 1; i <= postings; i++) {
            JobPosting posting = jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), "" + i,
                    new PostingContent("Backend Developer", "Berlin, Germany", TestAnswers.AD, "https://example.com/" + i, NOW, null), NOW));
            qualityPostingRepository.save(new QualityPosting(posting, NOW));
        }
    }
}
