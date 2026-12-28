package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Reading again after a change of the instructions, on a real PostgreSQL, with fake answers of Claude. */
@SpringBootTest(properties = {"jobfinder.analysis.daily-limit=1", "jobfinder.analysis.again.max-dollars=0.12"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReadAgainTest {

    private static final Instant NOW = Instant.parse("2026-12-28T06:00:10Z");
    /** Read by Opus it costs 0.0222 dollars. */
    private static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);

    @Autowired
    ReadAgain readAgain;

    @Autowired
    RoundLock roundLock;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    /** The daily limit here is 1: this command has its own maximum. */
    @Test
    void itReadsOnlyTheOpenAdsReadWithOlderInstructions() {
        read(1, null);
        read(2, "older");
        read(3, Instructions.HASH);
        JobPosting closed = read(4, null);
        closed.close(NOW);
        jobPostingRepository.save(closed);
        jobPostingRepository.save(posting(5)); // waiting
        claudeSays(TestAnswers.good(), USAGE);

        assertThat(readAgain.status().toRead()).isEqualTo(2);
        AnalysisSummary summary = readToTheEnd();

        assertThat(summary.analyzed()).isEqualTo(2);
        assertThat(summary.dollars()).isEqualByComparingTo("0.0444");
        verify(claudeClient, times(2)).read(any(), any());
        assertThat(readAgain.status().toRead()).isZero();
        assertThat(analysisDayRepository.count()).isZero();
        assertThatThrownBy(() -> readAgain.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("No ad to read again");
    }

    @Test
    void anAnswerThatCannotBeUsedLeavesTheOldFacts() {
        JobPosting posting = read(1, null);
        claudeSays(TestAnswers.withMadeUpSentence(), USAGE);

        assertThat(readToTheEnd().failed()).isEqualTo(1);

        assertThat(jobPostingRepository.findById(posting.getId()).orElseThrow().getAnalysisStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(analysisRepository.findByJobPosting(posting).orElseThrow().getMinYears()).isEqualTo(2);
        assertThat(readAgain.status().toRead()).isEqualTo(1);
    }

    /** Expensive ads, 0.08 dollars each: after the first one, the second could go over 0.12. */
    @Test
    void itStopsBeforeTheMaximumAndTheSameCommandGoesOn() {
        read(1, null);
        read(2, null);
        claudeSays(TestAnswers.good(), new TokenUsage(20000, 0, 0, 0));

        assertThat(readToTheEnd().stopped()).isEqualTo("the next reading could go over 0.12 dollars");
        assertThat(readAgain.status().toRead()).isEqualTo(1);

        assertThat(readToTheEnd().stopped()).isNull();
        verify(claudeClient, times(2)).read(any(), any());
    }

    @Test
    void whileClaudeIsReadingItDoesNotStart() {
        read(1, null);

        roundLock.tryRun(() -> {
            assertThatThrownBy(() -> readAgain.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("already reading");
            return true;
        });

        verifyNoInteractions(claudeClient);
    }

    @Test
    void theCommandAsksForThePassword() throws Exception {
        read(1, null);

        mockMvc.perform(get("/analysis/blocks/again")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/analysis/blocks/again")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analysis/blocks/again").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.toRead").value(1)).andExpect(jsonPath("$.maxDollars").value(0.12));
        verifyNoInteractions(claudeClient);
    }

    private AnalysisSummary readToTheEnd() {
        readAgain.start();
        await().atMost(Duration.ofSeconds(20)).until(() -> !readAgain.status().running());
        await().atMost(Duration.ofSeconds(20)).until(() -> roundLock.tryRun(() -> true).orElse(false));
        return readAgain.status().last();
    }

    private void claudeSays(PostingAnswer facts, TokenUsage usage) {
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(facts, null, usage));
    }

    /** An ad already read, with this version of the instructions. */
    private JobPosting read(int number, String instructions) {
        JobPosting posting = posting(number);
        posting.analysisDone();
        jobPostingRepository.save(posting);
        Analysis analysis = new Analysis(posting);
        analysis.update(AnswerChecker.check(TestAnswers.good(), JobText.of(posting)), "claude-opus-5-6", NOW);
        analysisRepository.save(analysis);
        jdbcTemplate.update("UPDATE analysis SET instructions_hash = ? WHERE job_posting_id = ?", instructions, posting.getId());
        return posting;
    }

    private JobPosting posting(int number) {
        return new JobPosting(companyRepository.findAll().getFirst(), "" + number, new PostingContent("Backend Developer",
                "Berlin, Germany", TestAnswers.AD + "<p>Job " + number + "</p>", "https://example.com/" + number, NOW, null), NOW);
    }
}
