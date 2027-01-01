package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The blocks on a real PostgreSQL, with fake answers of Claude: small blocks of 2, 3 and all the others, then of 1 and the ones waiting. */
@SpringBootTest(properties = {"jobfinder.analysis.daily-limit=1", "jobfinder.analysis.blocks.sizes=2,3,all,1,waiting",
        "jobfinder.analysis.blocks.max-dollars=1,0.05,1,1,1", "jobfinder.analysis.batch.check-every=1h", "jobfinder.analysis.blocks.sample=2"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BlockReaderTest {

    private static final Instant NOW = Instant.parse("2026-12-28T06:00:10Z");
    private static final String GOOD_ANSWER = """
            {"softwareDeveloper": {"source": "STATED", "evidence": "Backend Developer", "value": true},
             "place": {"source": "STATED", "evidence": "Berlin, Germany", "countries": ["DE"], "cities": ["Berlin"]},
             "minYears": {"sentence": "2+ years of experience with Java", "value": 2},
             "seniority": {"explanation": "Two years.", "value": "JUNIOR"},
             "requiredLanguages": {"source": "STATED", "evidence": "Fluent English is required", "languages": ["English"]},
             "residenceRequired": {"source": "NOT_STATED", "evidence": "", "value": null},
             "workMode": {"source": "NOT_STATED", "evidence": "", "value": null}}""";

    @Autowired
    BlockReader blockReader;

    @Autowired
    RoundLock roundLock;

    @Autowired
    AnalysisService analysisService;

    @Autowired
    ReadAgain readAgain;

    @Autowired
    AutomaticAnalysis automaticAnalysis;

    @Autowired
    ReadingBlockRepository blockRepository;

    @Autowired
    ReadingBlockPostingRepository blockPostingRepository;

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
        blockPostingRepository.deleteAll();
        blockRepository.deleteAll();
        readingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void beforeTheStartItSaysHowManyAdsAndHowMuch() {
        save(7);

        assertThat(blockReader.blocks()).extracting(Block::ads).containsExactly(2, 3, 2, 0, 0);
        assertThat(blockReader.blocks()).extracting(Block::expectedDollars)
                .containsExactly(new BigDecimal("0.02"), new BigDecimal("0.03"), new BigDecimal("0.02"), new BigDecimal("0.00"), new BigDecimal("0.00"));
        assertThat(blockReader.blocks()).extracting(Block::state).containsOnly(Block.State.NOT_STARTED);
        verifyNoInteractions(claudeClient);
    }

    /** The daily limit here is 1: a block has its own limits. */
    @Test
    void aBlockReadsItsAdsAndLeavesTheDailyLimitAlone() {
        save(4);

        Block block = readNextBlock();

        assertThat(block.number()).isEqualTo(1);
        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.0222");
        assertThat(analysisDayRepository.count()).isZero();
        assertThat(waiting()).isEqualTo(2);
    }

    @Test
    void theNextBlockWaitsForTheCheckAndForMyApproval() throws Exception {
        save(4);
        assertThatThrownBy(() -> blockReader.approve(1)).isInstanceOf(BlockRefused.class);
        readNextBlock();

        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("check it and approve it");
        assertThatThrownBy(() -> blockReader.approve(1)).isInstanceOf(BlockRefused.class).hasMessageContaining("not compared yet");
        assertThat(claude.adsSent()).isEqualTo(2);

        compare(1, answers(1, GOOD_ANSWER)).andExpect(jsonPath("$.complete").value(true));
        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class);
        assertThat(blockReader.approve(1).state()).isEqualTo(Block.State.APPROVED);
        assertThat(readNextBlock().number()).isEqualTo(2);
    }

    /** Every ad counts 0.02 dollars until it is read, and the maximum here is 0.05: first two leave, then there is no room for the third. */
    @Test
    void whatLeavesNeverCostsMoreThanTheMaximum() throws Exception {
        save(8);
        finish(1);
        claude.answers = text -> new ClaudeClient.Answer(TestAnswers.good(), null, new TokenUsage(9000, 0, 0, 0)); // 0.018 dollars each

        Block block = readNextBlock();

        assertThat(block.state()).isEqualTo(Block.State.STOPPED);
        assertThat(block.stopped()).isEqualTo("the other 1 ads could go over 0.05 dollars");
        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.036").isLessThan(block.maxDollars());
        assertThat(readNextBlock().dollars()).isEqualByComparingTo("0.036"); // the same command does not help
        assertThat(claude.adsSent()).isEqualTo(4);
    }

    /** Cheaper than they can be: the room left is enough for the third one, which leaves in a second batch. */
    @Test
    void whenTheAnswersCostLessTheOthersLeaveByThemselves() throws Exception {
        save(5);
        finish(1);

        Block block = readNextBlock();

        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(block.read()).isEqualTo(3);
        assertThat(claude.got).extracting(Map::size).containsExactly(2, 2, 1);
    }

    @Test
    void whileTheBatchIsOutNothingElseStarts() throws Exception {
        save(2);
        claude.ready = false;
        blockReader.start();
        awaitSent(1);

        blockReader.check();

        Block block = blockReader.blocks().getFirst();
        assertThat(block.state()).isEqualTo(Block.State.READING);
        assertThat(block.inABatch()).isEqualTo(2);
        assertThat(block.toRead()).isEqualTo(2);
        mockMvc.perform(post("/analysis/blocks").with(httpBasic("admin", "local"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.problem").value("Claude is already reading: wait for the end"));
        assertThat(analysisService.analyzeWaiting(10).stopped()).startsWith("a batch is out");
        assertThatThrownBy(() -> readAgain.start(false)).isInstanceOf(BlockRefused.class);
        assertThat(claude.adsSent()).isEqualTo(2);

        claude.ready = true;
        assertThat(waitForTheEnd().read()).isEqualTo(2);
        assertThat(claude.adsSent()).isEqualTo(2);
    }

    /** The reading stops while it saves the answers: the ones already saved are not counted twice, and no batch leaves again. */
    @Test
    void afterARestartWhileSavingTheSameBatchIsCollected() {
        save(2);
        AtomicInteger asked = new AtomicInteger();
        claude.answers = text -> {
            if (asked.incrementAndGet() == 2) {
                throw new IllegalStateException("the reading was turned off");
            }
            return new ClaudeClient.Answer(TestAnswers.good(), null, MadeUpBatches.USAGE);
        };
        blockReader.start();
        awaitSent(1);
        blockReader.check();
        assertThat(blockReader.blocks().getFirst().read()).isEqualTo(1);
        assertThat(blockReader.blocks().getFirst().inABatch()).isEqualTo(1);

        Block block = waitForTheEnd(); // no command: after a restart it goes on by itself

        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.0222");
        assertThat(claude.got).hasSize(1);
    }

    /** The batch left, and we stopped before writing down its number. */
    @Test
    void aBatchWhoseNumberWasLostIsFoundAndNotPaidTwice() {
        save(2);
        claude.lost = new ClaudeUnavailableException(new RuntimeException("timeout"), true, true);
        blockReader.start();
        awaitSent(1);
        assertThat(batchRepository.findByFinishedAtIsNull().orElseThrow().getClaudeId()).isNull();

        Block block = waitForTheEnd();

        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.0222");
        assertThat(claude.got).hasSize(1);
    }

    /** Written by hand: a batch of 12 minutes ago that Claude never got. */
    @Test
    void aBatchThatNeverArrivedLeavesAgain() {
        save(2);
        ReadingBlock block = blockRepository.saveAndFlush(new ReadingBlock(1, BigDecimal.ONE, NOW));
        ReadingBatch lost = batchRepository.saveAndFlush(new ReadingBatch(ReadingBatch.Purpose.BLOCK, block.getNumber(), Instant.now().minusSeconds(720)));
        readingRepository.findAll().forEach(posting -> {
            blockPostingRepository.save(new ReadingBlockPosting(1, posting.getPostingId()));
            batchPostingRepository.save(new ReadingBatchPosting(lost.getId(), posting));
        });

        blockReader.check();

        assertThat(claude.got).hasSize(1);
        assertThat(waitForTheEnd().read()).isEqualTo(2);
        assertThat(claude.got).hasSize(1);
    }

    @Test
    void untilWeKnowIfItArrivedNothingLeaves() {
        save(2);
        claude.lost = new ClaudeUnavailableException(new RuntimeException("timeout"), true, true);
        blockReader.start();
        awaitSent(1);
        when(claudeClient.findBatch(any(), anyInt(), any())).thenReturn(Optional.empty());

        blockReader.check();
        blockReader.check();

        assertThat(claude.got).hasSize(1);
        assertThat(batchRepository.existsByFinishedAtIsNull()).isTrue();
    }

    @Test
    void anAdThatExpiredGoesInTheNextBatch() {
        save(2);
        AtomicInteger asked = new AtomicInteger();
        claude.answers = text -> asked.incrementAndGet() == 1 ? null : new ClaudeClient.Answer(TestAnswers.good(), null, MadeUpBatches.USAGE);

        Block block = readNextBlock();

        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.0222"); // the expired one was not paid
        assertThat(claude.got).extracting(Map::size).containsExactly(2, 1);
    }

    @Test
    void ifClaudeReadsNothingItStopsAndDoesNotTryForEver() {
        save(2);
        claude.answers = text -> null;

        Block block = readNextBlock();

        assertThat(block.state()).isEqualTo(Block.State.STOPPED);
        assertThat(block.stopped()).isEqualTo("Claude read none of the 2 ads of the batch");
        assertThat(block.dollars()).isZero();
        assertThat(claude.got).hasSize(1);

        claude.answers = text -> new ClaudeClient.Answer(TestAnswers.good(), null, MadeUpBatches.USAGE);
        assertThat(readNextBlock().state()).isEqualTo(Block.State.TO_CHECK);
    }

    @Test
    void withoutCreditItStopsAndSaysWhy() {
        save(2);
        claude.refused = new ClaudeUnavailableException(new RuntimeException("credit too low"));

        Block block = readNextBlock();

        assertThat(block.stopped()).isEqualTo("Claude refused the ads: credit too low");
        assertThat(block.toRead()).isEqualTo(2);
        assertThat(batchRepository.existsByFinishedAtIsNull()).isFalse();
    }

    /** Claude is busy: the check of a minute later sends the same ads. */
    @Test
    void whenClaudeIsBusyItTriesAgainByItself() {
        save(2);
        when(claudeClient.prepareBatch(any())).thenThrow(new ClaudeUnavailableException(new RuntimeException("busy"), false, true))
                .thenReturn(TokenUsage.NONE);

        Block block = readNextBlock();

        assertThat(block.read()).isEqualTo(2);
        assertThat(claude.got).hasSize(1);
    }

    @Test
    void theSameTextLeavesOnlyOnce() {
        for (int i = 1; i <= 2; i++) {
            readingList.receive(MadeUpAd.of(i, "Backend Developer", TestAnswers.AD, NOW));
        }

        Block block = readNextBlock();

        assertThat(block.read()).isEqualTo(2);
        assertThat(claude.adsSent()).isEqualTo(1);
        assertThat(block.dollars()).isEqualByComparingTo("0.0111");
    }

    @Test
    void anAdThatChangesWhileClaudeReadsIsReadAgain() {
        save(2);
        claude.ready = false;
        blockReader.start();
        awaitSent(1);
        readingList.receive(MadeUpAd.of(1, "Backend Developer", TestAnswers.AD + "<p>All new</p>", NOW));
        claude.ready = true;

        Block block = waitForTheEnd();

        assertThat(block.read()).isEqualTo(2);
        assertThat(claude.got).extracting(Map::size).containsExactly(2, 1);
        assertThat(claude.got.getLast().values()).allSatisfy(text -> assertThat(text.description()).contains("All new"));
        assertThat(readingRepository.findById(1L).orElseThrow().isReadAsItIsNow()).isTrue();
    }

    /** Written by hand as a restart leaves it: started, and one ad already read but not written down. */
    @Test
    void afterARestartInTheMiddleItGoesOnFromThere() {
        save(2);
        ReadingBlock block = new ReadingBlock(1, BigDecimal.ONE, NOW);
        blockRepository.save(block);
        List<Reading> postings = readingRepository.findAll();
        postings.forEach(posting -> blockPostingRepository.save(new ReadingBlockPosting(1, posting.getPostingId())));
        Reading read = postings.getFirst();
        read.done(read.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(read)), "claude-opus-5-6", Instructions.HASH, NOW);
        readingRepository.save(read);
        assertThat(blockReader.blocks().getFirst().state()).isEqualTo(Block.State.READING);

        assertThat(waitForTheEnd().read()).isEqualTo(2);

        assertThat(claude.adsSent()).isEqualTo(1);
    }

    /** Three answers with a made-up sentence: every one is paid, then the app gives up on that ad. */
    @Test
    void anUnusableAnswerIsPaidAndTheAdIsTriedAgain() throws Exception {
        save(2);
        claude.answers = text -> new ClaudeClient.Answer(text.description().contains("Job 1") ? TestAnswers.withMadeUpSentence() : TestAnswers.good(),
                null, MadeUpBatches.USAGE);

        Block block = readNextBlock();

        assertThat(block.failed()).isEqualTo(1);
        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(claude.got).extracting(Map::size).containsExactly(2, 1, 1);
        assertThat(block.dollars()).isEqualByComparingTo("0.0444");
        assertThat(readingRepository.findById(1L).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.FAILED);
        sample(1).andExpect(jsonPath("$.ads.length()").value(1));
    }

    /** The block "all" also takes the ads read with older instructions. If the new answer cannot be used, the old facts stay. */
    @Test
    void theBlockWithAllReadsAgainTheOldReadings() throws Exception {
        save(6);
        for (long id : new long[] {1, 2}) {
            Reading old = readingRepository.findById(id).orElseThrow();
            old.done(old.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(old)), "claude-opus-5-6", "older", NOW);
            readingRepository.save(old);
        }
        finish(1);
        finish(2);
        claude.answers = text -> new ClaudeClient.Answer(text.description().contains("Job 1") ? TestAnswers.withMadeUpSentence() : TestAnswers.good(),
                null, MadeUpBatches.USAGE);

        Block block = readNextBlock();

        assertThat(block.ads()).isEqualTo(2);
        assertThat(block.read()).isEqualTo(1);
        assertThat(block.failed()).isEqualTo(1);
        assertThat(readingRepository.findReadWithOtherInstructions(Instructions.HASH)).containsExactly(1L);
        assertThat(readingRepository.findById(1L).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.DONE);
    }

    @Test
    void theAutomaticReadingWaitsForTheLastBlock() throws Exception {
        save(6);
        AutomaticReading settingOn = new AutomaticReading(true, blockReader);
        for (int number = 1; number <= 3; number++) {
            assertThat(settingOn.isOn()).isFalse();
            finish(number);
        }
        save(9); // the wider title filter let 3 more in
        finish(4);
        assertThat(settingOn.isOn()).isFalse();
        finish(5);

        assertThat(waiting()).isZero();
        assertThat(settingOn.isOn()).isTrue();
        assertThat(new AutomaticReading(false, blockReader).isOn()).isFalse();
        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("All the blocks are read");
    }

    /** With the settings the app ships with: also with every block approved and new ads waiting, Claude is called only by command. */
    @Test
    void nothingCallsClaudeOnItsOwn() throws Exception {
        save(6);
        for (int number = 1; number <= 3; number++) {
            finish(number);
        }
        save(9);
        finish(4);
        finish(5);
        save(12); // new ads, after the last block
        clearInvocations(claudeClient);

        automaticAnalysis.readTheNewOnes(); // 07:40 and 19:40
        automaticAnalysis.sendTheRest(); // every hour
        blockReader.check(); // every minute, and after a restart

        verifyNoInteractions(claudeClient);
        assertThat(waiting()).isEqualTo(3);

        // By hand it still reads, as many ads as asked
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, MadeUpBatches.USAGE));

        assertThat(analysisService.analyzeWaiting(2, 10, false).analyzed()).isEqualTo(2);
        assertThat(waiting()).isEqualTo(1);
    }

    /** The instructions changed after the old ads were read: the new arrivals are paid, the old ones are not paid again. */
    @Test
    void theBlockWithTheWaitingOnesDoesNotReadAgain() throws Exception {
        save(6);
        for (int number = 1; number <= 3; number++) {
            finish(number);
        }
        Reading old = readingRepository.findById(1L).orElseThrow();
        old.done(old.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(old)), "claude-opus-5-6", "older", NOW);
        readingRepository.save(old);
        save(9);
        finish(4);
        int before = claude.adsSent();

        Block block = readNextBlock();

        assertThat(block.number()).isEqualTo(5);
        assertThat(block.ads()).isEqualTo(2);
        assertThat(claude.adsSent() - before).isEqualTo(2);
        assertThat(readingRepository.findReadWithOtherInstructions(Instructions.HASH)).containsExactly(1L);
    }

    /** The other model must not know what the app says. */
    @Test
    void theSampleHasTheTextAndTheRulesButNotTheAnswers() throws Exception {
        save(5);
        finish(1);
        readNextBlock();

        String first = sample(2).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode sample = new JsonMapper().readTree(first);
        assertThat(sample.path("task").asString()).endsWith(Instructions.TEXT);
        assertThat(sample.path("ads")).hasSize(2); // 3 were read, the sample is of 2
        sample.path("ads").forEach(ad -> {
            assertThat(ad.propertyNames()).containsExactlyInAnyOrder("id", "title", "location", "workMode", "text");
            assertThat(ad.path("text").asString()).contains("2+ years of experience with Java");
        });
        assertThat(first).doesNotContain("Asks for 2 years and does not lead anyone."); // the explanation of the app
        assertThat(sample(2).andReturn().getResponse().getContentAsString()).isEqualTo(first);
    }

    @Test
    void theReportShowsOnlyTheAdsWithDifferentAnswers() throws Exception {
        save(2);
        readNextBlock();
        Map<Long, String> answers = answers(1, GOOD_ANSWER);
        Long different = answers.keySet().iterator().next();
        answers.put(different, GOOD_ANSWER.replace("{\"sentence\": \"2+ years of experience with Java\", \"value\": 2}", "{\"sentence\": \"\", \"value\": null}")
                .replace("JUNIOR", "MID"));

        String report = report(compare(1, answers).andExpect(jsonPath("$.same").value(1)).andExpect(jsonPath("$.ads").value(2)));

        assertThat(report).contains("The app and the other model agree on 1 ads of 2.",
                "/postings/" + different + ")", "| Minimum years | 2 | not stated | \"2+ years of experience with Java\" | none: the ad does not say it |",
                "Only for information: the level", "| Level | JUNIOR | MID |").doesNotContain("Countries", "NOT FINISHED");
        answers.keySet().stream().filter(id -> !id.equals(different)).forEach(id -> assertThat(report).doesNotContain("/postings/" + id + ")"));
    }

    @Test
    void withAMissingOrInventedAnswerTheCheckIsNotFinished() throws Exception {
        save(2);
        readNextBlock();
        Map<Long, String> answers = answers(1, GOOD_ANSWER);
        List<Long> ids = List.copyOf(answers.keySet());
        answers.remove(ids.get(0));
        answers.put(ids.get(1), GOOD_ANSWER.replace("2+ years of experience with Java", "5 years of Java"));

        String report = report(compare(1, answers).andExpect(jsonPath("$.complete").value(false)));

        assertThat(report).contains("NOT FINISHED", "`answers/" + ids.get(0) + ".json`: no answer",
                "`answers/" + ids.get(1) + ".json`: MIN_YEARS: this sentence is not in the ad: 5 years of Java");
        answers.put(ids.get(1), "not JSON");
        assertThat(report(compare(1, answers))).contains("not in the right form");
        assertThatThrownBy(() -> blockReader.approve(1)).isInstanceOf(BlockRefused.class);
    }

    @Test
    void theModelOfTheAppCannotCheckItself() throws Exception {
        save(2);
        readNextBlock();

        compare(1, answers(1, GOOD_ANSWER), "claude-opus-5-6").andExpect(status().isConflict());
        compare(1, answers(1, GOOD_ANSWER), " ").andExpect(status().isConflict());
    }

    @Test
    void anAdThatChangedInTheMeantimeIsLeftOut() throws Exception {
        save(2);
        readNextBlock();
        Map<Long, String> answers = answers(1, GOOD_ANSWER);
        readingList.receive(MadeUpAd.of(answers.keySet().iterator().next(), "Backend Developer", "<p>All new</p>", NOW));

        String report = report(compare(1, answers).andExpect(jsonPath("$.complete").value(true)).andExpect(jsonPath("$.ads").value(1)));

        assertThat(report).contains("Left out: 1 ads");
    }

    @Test
    void theFormOfTheTaskIsReallyTheOneTheAppReads() throws Exception {
        String task = BlockCheck.task();
        String form = task.substring(task.indexOf("```json") + 7, task.indexOf("```", task.indexOf("```json") + 7));
        PostingAnswer answer = new JsonMapper().readValue(form, PostingAnswer.class);

        assertThat(answer.minYears().value()).contains(2);
        assertThat(answer.residenceRequired().value()).isEmpty();
        assertThat(answer.place().countries()).containsExactly("DE");
    }

    @Test
    void withoutThePasswordThereIsNothing() throws Exception {
        mockMvc.perform(get("/analysis/blocks")).andExpect(status().isUnauthorized());
        for (String command : List.of("", "/1/sample", "/1/comparison?model=x", "/1/approval")) {
            mockMvc.perform(post("/analysis/blocks" + command)).andExpect(status().isUnauthorized());
        }
    }

    private Block readNextBlock() {
        int before = claude.got.size();
        blockReader.start();
        await().atMost(Duration.ofSeconds(20)).until(() -> claude.got.size() > before || blockReader.blocks().stream().anyMatch(block -> block.stopped() != null)
                || roundLock.tryRun(() -> true).orElse(false));
        return waitForTheEnd();
    }

    private void awaitSent(int batches) {
        await().atMost(Duration.ofSeconds(20)).until(() -> claude.got.size() == batches && roundLock.tryRun(() -> true).orElse(false));
    }

    /** The checks that in the real app come every minute. */
    private Block waitForTheEnd() {
        await().atMost(Duration.ofSeconds(20)).until(() -> {
            blockReader.check();
            return blockReader.blocks().stream().noneMatch(block -> block.state() == Block.State.READING);
        });
        return blockReader.blocks().stream().filter(block -> block.state() != Block.State.APPROVED && block.state() != Block.State.NOT_STARTED)
                .findFirst().orElseThrow();
    }

    private void finish(int number) throws Exception {
        assertThat(readNextBlock().number()).isEqualTo(number);
        compare(number, answers(number, GOOD_ANSWER)).andExpect(jsonPath("$.complete").value(true));
        blockReader.approve(number);
    }

    private Map<Long, String> answers(int block, String answer) throws Exception {
        Map<Long, String> answers = new HashMap<>();
        new JsonMapper().readTree(sample(block).andReturn().getResponse().getContentAsString()).path("ads")
                .forEach(ad -> answers.put(ad.path("id").asLong(), answer));
        return answers;
    }

    private ResultActions sample(int block) throws Exception {
        return mockMvc.perform(post("/analysis/blocks/" + block + "/sample").with(httpBasic("admin", "local")));
    }

    private ResultActions compare(int block, Map<Long, String> answers) throws Exception {
        return compare(block, answers, "claude-sonnet-5-6");
    }

    private ResultActions compare(int block, Map<Long, String> answers, String model) throws Exception {
        return mockMvc.perform(post("/analysis/blocks/" + block + "/comparison").param("model", model)
                .with(httpBasic("admin", "local")).contentType(MediaType.APPLICATION_JSON).content(new JsonMapper().writeValueAsString(answers)));
    }

    private static String report(ResultActions result) throws Exception {
        return new JsonMapper().readTree(result.andReturn().getResponse().getContentAsString()).path("report").asString();
    }

    private long waiting() {
        return readingRepository.findWaiting().size();
    }

    private void save(int postings) {
        for (int i = 1; i <= postings; i++) {
            readingList.receive(MadeUpAd.of(i, "Backend Developer", TestAnswers.AD + "<p>Job " + i + "</p>", NOW));
        }
    }
}
