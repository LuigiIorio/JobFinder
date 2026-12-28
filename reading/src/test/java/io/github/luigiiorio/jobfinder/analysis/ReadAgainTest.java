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

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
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

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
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
        read(1, null);
        claudeSays(TestAnswers.withMadeUpSentence(), USAGE);

        assertThat(readToTheEnd().failed()).isEqualTo(1);

        assertThat(readingRepository.findById(1L).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(readingRepository.findById(1L).orElseThrow().getFacts().minYears()).isEqualTo(2);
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
    private void read(int number, String instructions) {
        readingList.receive(posting(number));
        Reading reading = readingRepository.findById((long) number).orElseThrow();
        reading.done(reading.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(reading)), "claude-opus-5-6", instructions, NOW);
        readingRepository.save(reading);
    }

    private static PostingMessage posting(int number) {
        return MadeUpAd.of(number, "Backend Developer", TestAnswers.AD + "<p>Job " + number + "</p>", NOW);
    }
}
