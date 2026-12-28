package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import java.util.concurrent.CountDownLatch;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.PostingOutbox;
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

/** The blocks of old postings on a real PostgreSQL, with fake answers of Claude: small blocks of 2, 3 and all the others. */
@SpringBootTest(properties = {"jobfinder.analysis.daily-limit=1", "jobfinder.analysis.blocks.sizes=2,3,all",
        "jobfinder.analysis.blocks.max-dollars=1,0.12,1", "jobfinder.analysis.blocks.sample=2"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BlockReaderTest {

    private static final Instant NOW = Instant.parse("2026-12-28T06:00:10Z");
    /** Read by Opus it costs 0.0222 dollars. */
    private static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);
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
    ReadingBlockRepository blockRepository;

    @Autowired
    ReadingBlockPostingRepository blockPostingRepository;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    PostingOutbox postingOutbox;

    @Autowired
    ReadingRepository readingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        blockPostingRepository.deleteAll();
        blockRepository.deleteAll();
        readingRepository.deleteAll();
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void beforeTheStartItSaysHowManyAdsAndHowMuch() {
        save(7);

        assertThat(blockReader.blocks()).extracting(Block::ads).containsExactly(2, 3, 2);
        assertThat(blockReader.blocks()).extracting(Block::expectedDollars)
                .containsExactly(new BigDecimal("0.04"), new BigDecimal("0.06"), new BigDecimal("0.04"));
        assertThat(blockReader.blocks()).extracting(Block::state).containsOnly(Block.State.NOT_STARTED);
        verifyNoInteractions(claudeClient);
    }

    /** The daily limit here is 1: a block has its own limits. */
    @Test
    void aBlockReadsItsAdsAndLeavesTheDailyLimitAlone() {
        save(4);
        claudeSays(TestAnswers.good());

        Block block = readNextBlock();

        assertThat(block.number()).isEqualTo(1);
        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(block.read()).isEqualTo(2);
        assertThat(block.dollars()).isEqualByComparingTo("0.0444");
        assertThat(analysisDayRepository.count()).isZero();
        assertThat(waiting()).isEqualTo(2);
    }

    @Test
    void theNextBlockWaitsForTheCheckAndForMyApproval() throws Exception {
        save(4);
        claudeSays(TestAnswers.good());
        assertThatThrownBy(() -> blockReader.approve(1)).isInstanceOf(BlockRefused.class);
        readNextBlock();

        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("check it and approve it");
        assertThatThrownBy(() -> blockReader.approve(1)).isInstanceOf(BlockRefused.class).hasMessageContaining("not compared yet");
        verify(claudeClient, times(2)).read(any(), any());

        compare(1, answers(1, GOOD_ANSWER)).andExpect(jsonPath("$.complete").value(true));
        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class);
        assertThat(blockReader.approve(1).state()).isEqualTo(Block.State.APPROVED);
        assertThat(readNextBlock().number()).isEqualTo(2);
    }

    /** Expensive ads, 0.08 dollars each: after the first one, the second could go over 0.12. */
    @Test
    void itStopsBeforeTheMaximumAndGoesOnOnlyWithAHigherOne() throws Exception {
        save(8);
        claudeSays(TestAnswers.good());
        finish(1);
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, new TokenUsage(20000, 0, 0, 0)));

        Block block = readNextBlock();

        assertThat(block.state()).isEqualTo(Block.State.STOPPED);
        assertThat(block.stopped()).isEqualTo("the next reading could go over 0.12 dollars");
        assertThat(block.dollars()).isEqualByComparingTo("0.08").isLessThan(block.maxDollars());
        assertThat(readNextBlock().dollars()).isEqualByComparingTo("0.08");
        verify(claudeClient, times(3)).read(any(), any());
    }

    @Test
    void afterAStopTheSameCommandGoesOnWithoutPayingTwice() {
        save(2);
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, USAGE))
                .thenThrow(new ClaudeUnavailableException(new RuntimeException("no credit")));

        Block stopped = readNextBlock();
        assertThat(stopped.state()).isEqualTo(Block.State.STOPPED);
        assertThat(stopped.stopped()).isEqualTo("Claude did not answer about 1 ads");
        assertThat(stopped.toRead()).isEqualTo(1);

        reset(claudeClient);
        claudeSays(TestAnswers.good());
        Block finished = readNextBlock();

        assertThat(finished.number()).isEqualTo(1);
        assertThat(finished.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(finished.dollars()).isEqualByComparingTo("0.0444");
        verify(claudeClient, times(1)).read(any(), any());
    }

    /** Written by hand as a restart leaves it: started, no reason for the stop, and one ad already read but not written down. */
    @Test
    void afterARestartInTheMiddleItGoesOnFromThere() {
        save(2);
        claudeSays(TestAnswers.good());
        ReadingBlock block = new ReadingBlock(1, BigDecimal.ONE, NOW);
        blockRepository.save(block);
        List<JobPosting> postings = jobPostingRepository.findAll();
        postings.forEach(posting -> blockPostingRepository.save(new ReadingBlockPosting(1, posting.getId())));
        Reading read = readingRepository.findById(postings.getFirst().getId()).orElseThrow();
        read.done(read.getContentHash(), AnswerChecker.check(TestAnswers.good(), JobText.of(read)), "claude-opus-5-6", Instructions.HASH, NOW);
        readingRepository.save(read);
        assertThat(blockReader.blocks().getFirst().state()).isEqualTo(Block.State.READING);

        assertThat(readNextBlock().read()).isEqualTo(2);

        verify(claudeClient, times(1)).read(any(), any());
    }

    @Test
    void anAdWithAnUnusableAnswerIsPaidAndGoesToTheNextBlock() throws Exception {
        save(2);
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(TestAnswers.withMadeUpSentence(), null, USAGE),
                new ClaudeClient.Answer(TestAnswers.good(), null, USAGE));

        Block block = readNextBlock();

        assertThat(block.failed()).isEqualTo(1);
        assertThat(block.state()).isEqualTo(Block.State.TO_CHECK);
        assertThat(block.dollars()).isEqualByComparingTo("0.0444");
        assertThat(blockReader.blocks().get(1).ads()).isEqualTo(1);
        sample(1).andExpect(jsonPath("$.ads.length()").value(1));
    }

    @Test
    void twoCommandsTogetherStartOnlyOneBlock() throws Exception {
        save(2);
        CountDownLatch claudeIsThinking = new CountDownLatch(1);
        when(claudeClient.read(any(), any())).thenAnswer(call -> {
            claudeIsThinking.await();
            return new ClaudeClient.Answer(TestAnswers.good(), null, USAGE);
        });
        try {
            assertThat(blockReader.start().state()).isEqualTo(Block.State.READING);

            mockMvc.perform(post("/analysis/blocks").with(httpBasic("admin", "local"))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.problem").value("Claude is already reading: wait for the end"));
        } finally {
            claudeIsThinking.countDown();
        }
        waitForTheEnd();
        verify(claudeClient, times(2)).read(any(), any());
    }

    @Test
    void theAutomaticReadingWaitsForTheLastBlock() throws Exception {
        save(6);
        claudeSays(TestAnswers.good());
        AutomaticReading settingOn = new AutomaticReading(true, blockReader);
        for (int number = 1; number <= 3; number++) {
            assertThat(settingOn.isOn()).isFalse();
            finish(number);
        }

        assertThat(waiting()).isZero();
        assertThat(settingOn.isOn()).isTrue();
        assertThat(new AutomaticReading(false, blockReader).isOn()).isFalse();
        assertThatThrownBy(() -> blockReader.start()).isInstanceOf(BlockRefused.class).hasMessageContaining("All the old ads are read");
    }

    /** The other model must not know what the app says. */
    @Test
    void theSampleHasTheTextAndTheRulesButNotTheAnswers() throws Exception {
        save(5);
        claudeSays(TestAnswers.good());
        finish(1);
        readNextBlock();

        String first = sample(2).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode sample = new JsonMapper().readTree(first);
        assertThat(sample.path("task").asString()).endsWith(Instructions.TEXT);
        assertThat(sample.path("ads")).hasSize(2); // 3 were read, the sample is of 2
        sample.path("ads").forEach(ad -> {
            assertThat(ad.propertyNames()).containsExactlyInAnyOrder("id", "title", "location", "text");
            assertThat(ad.path("text").asString()).contains("2+ years of experience with Java");
        });
        assertThat(first).doesNotContain("Asks for 2 years and does not lead anyone."); // the explanation of the app
        assertThat(sample(2).andReturn().getResponse().getContentAsString()).isEqualTo(first);
    }

    @Test
    void theReportShowsOnlyTheAdsWithDifferentAnswers() throws Exception {
        save(2);
        claudeSays(TestAnswers.good());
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
        claudeSays(TestAnswers.good());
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
        claudeSays(TestAnswers.good());
        readNextBlock();

        compare(1, answers(1, GOOD_ANSWER), "claude-opus-5-6").andExpect(status().isConflict());
        compare(1, answers(1, GOOD_ANSWER), " ").andExpect(status().isConflict());
    }

    @Test
    void anAdThatChangedInTheMeantimeIsLeftOut() throws Exception {
        save(2);
        claudeSays(TestAnswers.good());
        readNextBlock();
        Map<Long, String> answers = answers(1, GOOD_ANSWER);
        JobPosting posting = jobPostingRepository.findById(answers.keySet().iterator().next()).orElseThrow();
        posting.refresh(new PostingContent("Backend Developer", "Berlin, Germany", "<p>All new</p>", "https://example.com/new", NOW, null), NOW);
        jobPostingRepository.save(posting);
        postingOutbox.sendChanged();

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
        blockReader.start();
        return waitForTheEnd();
    }

    /** The end of the reading is when somebody else could start one. */
    private Block waitForTheEnd() {
        await().atMost(Duration.ofSeconds(20)).until(() -> blockReader.blocks().stream().noneMatch(block -> block.state() == Block.State.READING));
        await().atMost(Duration.ofSeconds(20)).until(() -> roundLock.tryRun(() -> true).orElse(false));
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

    private void claudeSays(PostingAnswer facts) {
        when(claudeClient.read(any(), any())).thenReturn(new ClaudeClient.Answer(facts, null, USAGE));
    }

    private long waiting() {
        return jobPostingRepository.countByClosedAtIsNullAndAnalysisStatus(AnalysisStatus.WAITING);
    }

    private void save(int postings) {
        for (int i = 1; i <= postings; i++) {
            jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), "" + i, new PostingContent("Backend Developer",
                    "Berlin, Germany", TestAnswers.AD + "<p>Job " + i + "</p>", "https://example.com/" + i, NOW, null), NOW));
        }
        postingOutbox.sendChanged();
    }
}
