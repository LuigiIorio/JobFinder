package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Runs the analysis on a real PostgreSQL, with fake answers of Claude. */
@SpringBootTest(properties = "jobfinder.analysis.daily-limit=10")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class AnalysisServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");
    private static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);

    @Autowired
    AnalysisService analysisService;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    DailyLimit dailyLimit;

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
    void emptyDatabase() {
        readingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void savesTheFactsAndDoesNotReadThePostingAgain() throws Exception {
        save("1");
        claudeAnswers(TestAnswers.good());

        AnalysisSummary summary = analyze();

        assertThat(summary.analyzed()).isEqualTo(1);
        assertThat(summary.tokens()).isEqualTo(USAGE);
        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(analyze().analyzed()).isZero();
        verify(claudeClient, times(1)).read(any(), any());

        verify(messages, times(1)).send(argThat((ReadingMessage message) -> message.postingId() == 1 && message.status() == AnalysisStatus.DONE
                && message.facts().minYears() == 2 && message.facts().seniority() == Seniority.JUNIOR
                && message.facts().countries().equals(List.of("DE"))
                && message.facts().origins().get(Fact.MIN_YEARS).evidence().equals("2+ years of experience with Java")));
    }

    @Test
    void aPlaceOutsideTheAllowedCountriesIsLogged(CapturedOutput output) {
        readingList.receive(MadeUpAd.of(1, "Backend Developer", "Worksop, UK", TestAnswers.AD, NOW));
        claudeAnswers(TestAnswers.withPlace(new PostingAnswer.Place(PostingAnswer.AnswerSource.STATED,
                "Worksop, UK", List.of("GB"), List.of("Worksop"))));

        assertThat(analyze().analyzed()).isEqualTo(1);

        assertThat(output).contains("outside the allowed countries [GB]: location \"Worksop, UK\", Backend Developer (N26)");
    }

    @Test
    void allowedAndUnknownPlacesAreNotLogged(CapturedOutput output) {
        save("1");
        save("2");
        save("3");
        when(claudeClient.read(any(), any())).thenReturn(
                place(PostingAnswer.AnswerSource.STATED, List.of("GB", "DE")),
                place(PostingAnswer.AnswerSource.STATED, List.of("EU")),
                place(PostingAnswer.AnswerSource.NOT_STATED, List.of()));

        assertThat(analyze().analyzed()).isEqualTo(3);

        assertThat(output).doesNotContain("outside the allowed countries");
    }

    private static ClaudeClient.Answer place(PostingAnswer.AnswerSource source, List<String> countries) {
        return new ClaudeClient.Answer(TestAnswers.withPlace(new PostingAnswer.Place(source, "Berlin, Germany",
                countries, List.of())), null, USAGE);
    }

    @Test
    void aMadeUpSentenceIsTriedThreeTimesThenThePostingIsFailed() {
        save("1");
        claudeAnswers(TestAnswers.withMadeUpSentence());

        assertThat(analyze().failed()).isEqualTo(1);
        assertThat(status("1")).isEqualTo(AnalysisStatus.WAITING);
        analyze();
        analyze();

        assertThat(status("1")).isEqualTo(AnalysisStatus.FAILED);
        assertThat(stored("1").getError()).contains("5+ years of experience");
        assertThat(stored("1").getFacts()).isNull();
        analyze();
        verify(claudeClient, times(3)).read(any(), any());
    }

    @Test
    void whenClaudeDoesNotAnswerTheAttemptDoesNotCount() {
        save("1");
        when(claudeClient.read(any(), any())).thenThrow(new ClaudeUnavailableException(new RuntimeException("no credit")));

        for (int round = 0; round < 4; round++) {
            assertThat(analyze().noAnswer()).isEqualTo(1);
        }

        assertThat(status("1")).isEqualTo(AnalysisStatus.WAITING);
        assertThat(stored("1").getAttempts()).isZero();
    }

    @Test
    void fiveFailuresInARowStopTheRound() {
        for (int i = 1; i <= 7; i++) {
            save("" + i);
        }
        when(claudeClient.read(any(), any())).thenThrow(new ClaudeUnavailableException(new RuntimeException("down")));

        assertThat(analyze().stopped()).isEqualTo("5 failures in a row");
        verify(claudeClient, times(5)).read(any(), any());
    }

    @Test
    void failuresThatAreNotInARowDoNotStopTheRound() {
        for (int i = 1; i <= 9; i++) {
            save("" + i);
        }
        ClaudeClient.Answer good = new ClaudeClient.Answer(TestAnswers.good(), null, USAGE);
        ClaudeClient.Answer bad = new ClaudeClient.Answer(null, "incomplete answer", USAGE);
        when(claudeClient.read(any(), any())).thenReturn(bad, bad, bad, bad, good, bad, bad, bad, bad);

        AnalysisSummary summary = analyze();

        assertThat(summary.stopped()).isNull();
        assertThat(summary.failed()).isEqualTo(8);
    }

    @Test
    void aChangedTextIsReadAgainAndTheOldFactsStayUntilThen() throws Exception {
        save("1");
        claudeAnswers(TestAnswers.good());
        analyze();

        receive("1", TestAnswers.AD + "<p>New: free lunch.</p>");

        assertThat(status("1")).isEqualTo(AnalysisStatus.WAITING);
        assertThat(stored("1").getFacts().minYears()).isEqualTo(2);

        assertThat(analyze().analyzed()).isEqualTo(1);
        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(stored("1").getReadHash()).isEqualTo(stored("1").getContentHash());
    }

    /** The answer is about the old text: its facts are shown until the new text is read. */
    @Test
    void anAdThatChangesWhileClaudeReadsItWaitsForAnotherReading() {
        save("1");
        when(claudeClient.read(any(), any())).thenAnswer(call -> {
            receive("1", TestAnswers.AD + "<p>New line</p>");
            return new ClaudeClient.Answer(TestAnswers.good(), null, USAGE);
        }).thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, USAGE));

        assertThat(analyze().analyzed()).isEqualTo(1);

        assertThat(status("1")).isEqualTo(AnalysisStatus.WAITING);
        assertThat(stored("1").getReadHash()).isNotEqualTo(stored("1").getContentHash());

        assertThat(analyze().analyzed()).isEqualTo(1);
        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(analyze().analyzed()).isZero();
    }

    @Test
    void aFailedPostingIsTriedAgainWhenItsTextChanges() {
        save("1");
        claudeAnswers(TestAnswers.withMadeUpSentence());
        analyze();
        analyze();
        analyze();

        receive("1", TestAnswers.AD + "<p>New.</p>");

        assertThat(status("1")).isEqualTo(AnalysisStatus.WAITING);
        assertThat(stored("1").getAttempts()).isZero();
        assertThat(stored("1").getError()).isNull();
    }

    @Test
    void closedPostingsAreNotRead() {
        save("1");
        readingList.receive(MadeUpAd.closed(MadeUpAd.of(1, "Backend Developer", TestAnswers.AD + "<p>Job 1</p>", NOW)));

        analyze();

        verifyNoInteractions(claudeClient);
    }

    @Test
    void theManualAnalysisReadsOnlyAsManyPostingsAsAsked() throws Exception {
        save("1");
        save("2");
        save("3");
        claudeAnswers(TestAnswers.good());

        mockMvc.perform(post("/analysis").param("limit", "2").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.analyzed").value(2))
                .andExpect(jsonPath("$.dollars").value(0.0444));
    }

    @Test
    void theDailyLimitHoldsForAllTheRoundsOfTheDay(CapturedOutput output) throws Exception {
        for (int i = 1; i <= 12; i++) {
            save("" + i);
        }
        claudeAnswers(TestAnswers.good());

        // By hand first, then the way the automatic analysis does it
        mockMvc.perform(post("/analysis").param("limit", "7").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.analyzed").value(7))
                .andExpect(jsonPath("$.stopped").isEmpty());
        AnalysisSummary automatic = analysisService.analyzeWaiting(Integer.MAX_VALUE);

        assertThat(automatic.analyzed()).isEqualTo(3);
        assertThat(automatic.stopped()).isEqualTo("daily limit of 10 reached");
        assertThat(output).contains("daily limit of 10 reached, 2 postings keep waiting until tomorrow");
        assertThat(readingRepository.findWaiting().size()).isEqualTo(2);

        mockMvc.perform(post("/analysis").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.analyzed").value(0))
                .andExpect(jsonPath("$.stopped").value("daily limit of 10 reached"));
        verify(claudeClient, times(10)).read(any(), any());
    }

    @Test
    void aRoundByHandCanRaiseTheDailyLimitOnlyForItself() throws Exception {
        for (int i = 1; i <= 13; i++) {
            save(String.valueOf(i));
        }
        claudeAnswers(TestAnswers.good());

        mockMvc.perform(post("/analysis").param("limit", "100").param("dailyLimit", "12").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.analyzed").value(12))
                .andExpect(jsonPath("$.stopped").value("daily limit of 12 reached"));

        // The next round has the usual limit of 10 again
        assertThat(analyze().stopped()).isEqualTo("daily limit of 10 reached");
    }

    /** The ads that were here before the field get it with a new message: the text is the same, so nothing is paid. */
    @Test
    void theWorkModeOfTheJobBoardCanArriveLaterWithoutAnotherReading() throws Exception {
        save("1");
        claudeAnswers(TestAnswers.good());
        analyze();

        PostingMessage ad = MadeUpAd.of(1, "Backend Developer", TestAnswers.AD + "<p>Job 1</p>", NOW);
        readingList.receive(MadeUpAd.withWorkModeOnTheBoard(ad, WorkMode.REMOTE));

        assertThat(stored("1").getBoardWorkMode()).isEqualTo(WorkMode.REMOTE);
        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(analyze().analyzed()).isZero();
        verify(claudeClient, times(1)).read(any(), any());
    }

    /** Claude reads the job page too, so the same text next to another work mode can have another answer. */
    @Test
    void theSameTextWithAnotherWorkModeOnTheJobPageIsReadAgain() {
        save("1");
        claudeAnswers(TestAnswers.good());
        analyze();
        readingList.receive(MadeUpAd.withWorkModeOnTheBoard(MadeUpAd.of(2, "Backend Developer", TestAnswers.AD + "<p>Job 1</p>", NOW), WorkMode.HYBRID));

        AnalysisSummary summary = analyze();

        assertThat(summary.reused()).isZero();
        assertThat(summary.analyzed()).isEqualTo(1);
    }

    @Test
    void theSameTextIsReadOnceAndItsFactsAreCopied() {
        save("1");
        claudeAnswers(TestAnswers.good());
        analyze();
        // Another posting with the same title, place and text
        readingList.receive(MadeUpAd.of(2, "Backend Developer", TestAnswers.AD + "<p>Job 1</p>", NOW));

        AnalysisSummary summary = analyze();

        assertThat(summary.reused()).isEqualTo(1);
        assertThat(summary.analyzed()).isZero();
        assertThat(summary.dollars()).isZero();
        assertThat(status("2")).isEqualTo(AnalysisStatus.DONE);
        assertThat(analysisDayRepository.findAll().getFirst().getPaidAnswers()).isEqualTo(1);
        verify(claudeClient, times(1)).read(any(), any());
        assertThat(readingRepository.findAll()).hasSize(2).extracting(Reading::getFacts)
                .allSatisfy(facts -> assertThat(facts.origins().get(Fact.MIN_YEARS).evidence())
                        .isEqualTo("2+ years of experience with Java"));
    }

    @Test
    void aRoundByHandCanReadOnlyClearDeveloperTitles() throws Exception {
        save("1");
        save("2", "Engineer II");
        claudeAnswers(TestAnswers.good());

        mockMvc.perform(post("/analysis").param("clearTitles", "true").with(httpBasic("admin", "local")))
                .andExpect(jsonPath("$.analyzed").value(1));

        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(status("2")).isEqualTo(AnalysisStatus.WAITING);
    }

    /** It came in when the title filter was wider. What was already read stays, and is kept up to date. */
    @Test
    void aTitleThatDoesNotPassAnyMoreIsNotReadUnlessItWasAlreadyRead() {
        save("1", "Developer");
        claudeAnswers(TestAnswers.good());
        analyze();
        readingList.receive(MadeUpAd.of(1, "Data Scientist", TestAnswers.AD + "<p>New text</p>", NOW));
        save("2", "Data Scientist");

        assertThat(readingRepository.findWaiting()).extracting(WaitingPosting::id).containsExactly(1L);
        analyze();

        assertThat(status("1")).isEqualTo(AnalysisStatus.DONE);
        assertThat(status("2")).isEqualTo(AnalysisStatus.WAITING);
        assertThat(readingRepository.findWaiting()).isEmpty();
    }

    @Test
    void unusableAnswersCountForTheDailyLimitButNoAnswerDoesNot() {
        save("1");
        save("2");
        when(claudeClient.read(any(), any()))
                .thenReturn(new ClaudeClient.Answer(null, "incomplete answer", USAGE))
                .thenThrow(new ClaudeUnavailableException(new RuntimeException("down")));

        analyze();

        assertThat(analysisDayRepository.findAll()).singleElement()
                .extracting(AnalysisDay::getPaidAnswers).isEqualTo(1);
    }

    @Test
    void theDailyLimitStartsAgainAtMidnightInBerlin() {
        Instant lastSecond = Instant.parse("2026-12-10T22:59:59Z");
        for (int i = 0; i < 10; i++) {
            assertThat(dailyLimit.left(lastSecond)).isEqualTo(10 - i);
            dailyLimit.countPaidAnswer(lastSecond);
        }

        assertThat(dailyLimit.left(lastSecond)).isZero();
        assertThat(dailyLimit.left(lastSecond.plusSeconds(1))).isEqualTo(10);
    }

    private AnalysisSummary analyze() {
        return analysisService.analyzeWaiting(100);
    }

    private void claudeAnswers(PostingAnswer facts) {
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(facts, null, USAGE));
    }

    private void save(String id) {
        save(id, "Backend Developer");
    }

    private void save(String id, String title) {
        readingList.receive(MadeUpAd.of(Long.parseLong(id), title, TestAnswers.AD + "<p>Job " + id + "</p>", NOW));
    }

    /** The company changed the text. */
    private void receive(String id, String html) {
        readingList.receive(MadeUpAd.of(Long.parseLong(id), "Backend Developer", html, NOW));
    }

    private AnalysisStatus status(String id) {
        return stored(id).getStatus();
    }

    private Reading stored(String id) {
        return readingRepository.findById(Long.parseLong(id)).orElseThrow();
    }
}
