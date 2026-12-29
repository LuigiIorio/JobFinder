package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Reading again after a change of the instructions, on a real PostgreSQL, with fake answers of Claude. */
@SpringBootTest(properties = {"jobfinder.analysis.daily-limit=1", "jobfinder.analysis.again.max-dollars=0.05", "jobfinder.analysis.again.failed-max-dollars=0.05",
        "jobfinder.analysis.batch.check-every=1h"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReadAgainTest {

    private static final Instant NOW = Instant.parse("2026-12-28T06:00:10Z");

    @Autowired
    ReadAgain readAgain;

    @Autowired
    RoundLock roundLock;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    ReadingList readingList;

    @Autowired
    ReadingRepository readingRepository;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    Messages messages;

    @MockitoBean
    KafkaServer kafkaServer;

    @MockitoBean
    ClaudeClient claudeClient;

    @Autowired
    BlockReader blockReader;

    @Autowired
    ReadingBatchRepository batchRepository;

    @Autowired
    ReadingBatchPostingRepository batchPostingRepository;

    private MadeUpBatches claude;

    @BeforeEach
    void claudeAnswers() {
        claude = new MadeUpBatches(claudeClient);
    }

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        batchPostingRepository.deleteAll();
        batchRepository.deleteAll();
        readingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    /** The daily limit here is 1: this command has its own maximum. */
    @Test
    void itReadsOnlyTheOpenAdsReadWithOlderInstructions() {
        read(1, null);
        read(2, "older");
        read(3, Instructions.HASH);
        read(4, null);
        readingList.receive(MadeUpAd.closed(posting(4)));
        readingList.receive(posting(5)); // waiting

        assertThat(readAgain.status().toRead()).isEqualTo(2);
        AnalysisSummary summary = readToTheEnd();

        assertThat(summary.analyzed()).isEqualTo(2);
        assertThat(summary.dollars()).isEqualByComparingTo("0.0222");
        assertThat(claude.adsSent()).isEqualTo(2);
        assertThat(readAgain.status().toRead()).isZero();
        assertThat(analysisDayRepository.count()).isZero();
        assertThatThrownBy(() -> readAgain.start(false)).isInstanceOf(BlockRefused.class).hasMessageContaining("No ad to read again");
    }

    /** 30 dollars for all the ads, about one for the ones that are probably wrong. */
    @Test
    void itCanReadOnlyTheAdsWhoseOldAnswerIsProbablyWrong() throws Exception {
        readAsHybrid(1);
        readingList.receive(MadeUpAd.withWorkModeOnTheBoard(posting(1), WorkMode.HYBRID));
        readAsHybrid(2);
        readingList.receive(MadeUpAd.withWorkModeOnTheBoard(posting(2), WorkMode.REMOTE));
        readAsHybrid(3);
        read(4, null, "Software Architect");
        read(5, Instructions.HASH, "Software Architect");

        assertThat(readAgain.status().toRead()).isEqualTo(4);
        mockMvc.perform(get("/analysis/blocks/again").param("doubtful", "true").with(httpBasic("admin", "local"))).andExpect(jsonPath("$.toRead").value(2));

        readAgain.start(true);
        blockReader.check();

        assertThat(claude.adsSent()).isEqualTo(2);
        assertThat(readAgain.status(true).toRead()).isZero();
        assertThat(readAgain.status().toRead()).isEqualTo(2);
    }

    @Test
    void anAnswerThatCannotBeUsedLeavesTheOldFacts() {
        read(1, null);
        claude.answers = text -> new ClaudeClient.Answer(TestAnswers.withMadeUpSentence(), null, MadeUpBatches.USAGE);

        assertThat(readToTheEnd().failed()).isEqualTo(1);

        assertThat(readingRepository.findById(1L).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(readingRepository.findById(1L).orElseThrow().getFacts().minYears()).isEqualTo(2);
        assertThat(readAgain.status().toRead()).isEqualTo(1);
    }

    /** Every ad counts 0.02 dollars, and the maximum here is 0.05: two leave, the third one with the next command. */
    @Test
    void itSendsOnlyWhatTheMaximumIsEnoughForAndTheSameCommandGoesOn() {
        read(1, null);
        read(2, null);
        read(3, null);

        assertThat(readToTheEnd().analyzed()).isEqualTo(2);
        assertThat(readAgain.status().toRead()).isEqualTo(1);

        assertThat(readToTheEnd().analyzed()).isEqualTo(1);
        assertThat(claude.adsSent()).isEqualTo(3);
    }

    @Test
    void ifClaudeRefusesTheCommandSaysIt() {
        read(1, null);
        claude.refused = new ClaudeUnavailableException(new RuntimeException("credit too low"));

        assertThatThrownBy(() -> readAgain.start(false)).isInstanceOf(BlockRefused.class).hasMessage("Claude did not take the ads: credit too low");
        assertThat(readAgain.status().running()).isFalse();
    }

    @Test
    void whileClaudeIsReadingItDoesNotStart() {
        read(1, null);

        roundLock.tryRun(() -> {
            assertThatThrownBy(() -> readAgain.start(false)).isInstanceOf(BlockRefused.class).hasMessageContaining("already reading");
            return true;
        });

        verifyNoInteractions(claudeClient);
    }

    /** They failed for a mistake of ours, now corrected: one more try, and only one. The maximum here is 0.05, so two leave. */
    @Test
    void theAdsThatFailedGetOneMoreTry() throws Exception {
        for (int number = 1; number <= 3; number++) {
            fail(number);
        }
        readingList.receive(posting(4)); // waiting, not failed

        mockMvc.perform(post("/analysis/blocks/failed")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analysis/blocks/failed").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3)).andExpect(jsonPath("$[0].error").value("unknown country"));

        claude.answers = text -> text.description().contains("Job 3") ? new ClaudeClient.Answer(TestAnswers.good(), null, MadeUpBatches.USAGE)
                : new ClaudeClient.Answer(TestAnswers.withMadeUpSentence(), null, MadeUpBatches.USAGE);
        mockMvc.perform(post("/analysis/blocks/failed").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true));
        blockReader.check();

        assertThat(claude.adsSent()).isEqualTo(2);
        assertThat(statusOf(3)).isEqualTo(AnalysisStatus.DONE);
        assertThat(statusOf(2)).isEqualTo(AnalysisStatus.FAILED);
        assertThat(statusOf(1)).isEqualTo(AnalysisStatus.FAILED);
        assertThat(statusOf(4)).isEqualTo(AnalysisStatus.WAITING);
        assertThat(readAgain.failed()).hasSize(2);
        assertThat(analysisDayRepository.count()).isZero();
    }

    @Test
    void withoutFailedAdsItSaysIt() {
        readingList.receive(posting(1));

        assertThatThrownBy(() -> readAgain.startFailed()).isInstanceOf(BlockRefused.class).hasMessage("No ad failed");
        verifyNoInteractions(claudeClient);
    }

    @Test
    void theCommandAsksForThePassword() throws Exception {
        read(1, null);

        mockMvc.perform(get("/analysis/blocks/again")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/analysis/blocks/again")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analysis/blocks/again").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.toRead").value(1)).andExpect(jsonPath("$.maxDollars").value(0.05));
        verifyNoInteractions(claudeClient);
    }

    private AnalysisSummary readToTheEnd() {
        assertThat(readAgain.start(false).running()).isTrue();
        blockReader.check();
        assertThat(readAgain.status().running()).isFalse();
        return readAgain.status().last();
    }

    private void fail(int number) {
        readingList.receive(posting(number));
        Reading reading = readingRepository.findById((long) number).orElseThrow();
        for (int attempt = 1; attempt <= AnalysisService.MAX_ATTEMPTS; attempt++) {
            reading.failed(reading.getContentHash(), "unknown country", AnalysisService.MAX_ATTEMPTS);
        }
        readingRepository.save(reading);
    }

    private AnalysisStatus statusOf(long id) {
        return readingRepository.findById(id).orElseThrow().getStatus();
    }

    /** An ad already read, with this version of the instructions. */
    private void read(int number, String instructions) {
        read(number, instructions, "Backend Developer");
    }

    private void readAsHybrid(int number) {
        read(number, null);
        Reading reading = readingRepository.findById((long) number).orElseThrow();
        reading.done(reading.getContentHash(), new Facts(true, List.of("DE"), List.of("Berlin"), 2, null, List.of("English"), null, WorkMode.HYBRID, null,
                List.of(), Map.of()), "claude-opus-5-6", null, NOW);
        readingRepository.save(reading);
    }

    private void read(int number, String instructions, String title) {
        readingList.receive(MadeUpAd.of(number, title, TestAnswers.AD + "<p>Job " + number + "</p>", NOW));
        Reading reading = readingRepository.findById((long) number).orElseThrow();
        reading.done(reading.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(reading)), "claude-opus-5-6", instructions, NOW);
        readingRepository.save(reading);
    }

    private static PostingMessage posting(int number) {
        return MadeUpAd.of(number, "Backend Developer", TestAnswers.AD + "<p>Job " + number + "</p>", NOW);
    }
}
