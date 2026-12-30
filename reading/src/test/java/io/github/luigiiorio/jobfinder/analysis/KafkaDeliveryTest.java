package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.luigiiorio.jobfinder.KafkaInDocker;
import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.message.Topics;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** An ad arrives through a real Kafka, Claude reads it, and the answer leaves through Kafka. */
@SpringBootTest(properties = {"spring.kafka.admin.auto-create=true", "spring.kafka.listener.auto-startup=true"})
@Import({TestcontainersConfiguration.class, KafkaInDocker.class})
@ExtendWith(OutputCaptureExtension.class)
class KafkaDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");
    private static final Duration A_WHILE = Duration.ofSeconds(30);

    @Autowired
    Messages messages;

    @Autowired
    AnalysisService analysisService;

    @Autowired
    ReadingRepository readingRepository;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        readingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    @Test
    void anAdIsReadAndItsFactsLeave() {
        claudeAnswers();
        messages.send(ad(1));
        awaitReading(1);

        assertThat(analysisService.analyzeWaiting(10).analyzed()).isEqualTo(1);

        assertThat(readingRepository.findToSend()).isEmpty();
        ReadingMessage answer = answersAbout(1).getLast();
        assertThat(answer.status()).isEqualTo(AnalysisStatus.DONE);
        assertThat(answer.contentHash()).isEqualTo(ad(1).contentHash());
        assertThat(answer.facts()).isEqualTo(readingRepository.findById(1L).orElseThrow().getFacts());
        assertThat(answer.facts().minYears()).isEqualTo(2);
    }

    @Test
    void theSameMessageTwiceIsNotReadNorPaidTwice() {
        claudeAnswers();
        messages.send(ad(2));
        awaitReading(2);
        analysisService.analyzeWaiting(10);

        messages.send(ad(2));
        messages.send(ad(3));
        awaitReading(3); // it travels behind the repeated message: when it is here, that one has arrived

        assertThat(readingRepository.findById(2L).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(analysisService.analyzeWaiting(10).analyzed()).isEqualTo(1); // only the other ad
        verify(claudeClient, times(2)).read(any(), any());
    }

    @Test
    void aMessageThatCannotBeReadIsLeftOutAndTheNextOnesArrive(CapturedOutput output) {
        kafka.send(Topics.POSTINGS, "7", "this is not a posting").join();
        messages.send(ad(8));

        awaitReading(8);
        assertThat(output).contains("Message left out, topic jobfinder.postings, key 7");
    }

    /** With the disk full PostgreSQL answers, but saves nothing. The ad must not be left out: it would never come again. */
    @Test
    void whileTheDatabaseIsFullTheMessagesWait(CapturedOutput output) {
        jdbcTemplate.execute("""
                CREATE FUNCTION disk_full() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'made up: no space left on device' USING ERRCODE = 'disk_full'; END $$""");
        jdbcTemplate.execute("CREATE TRIGGER disk_full BEFORE INSERT ON reading FOR EACH ROW EXECUTE FUNCTION disk_full()");
        try {
            messages.send(ad(9));
            await().atMost(A_WHILE).until(() -> output.getOut().split("made up: no space").length > 4); // then a wrong message is left out
        } finally {
            jdbcTemplate.execute("DROP FUNCTION disk_full() CASCADE");
        }

        awaitReading(9);
    }

    private static PostingMessage ad(long id) {
        return MadeUpAd.of(id, "Backend Developer", TestAnswers.AD + "<p>Job " + id + "</p>", NOW);
    }

    private void awaitReading(long id) {
        await().atMost(A_WHILE).until(() -> readingRepository.existsById(id));
    }

    private List<ReadingMessage> answersAbout(long id) {
        List<ReadingMessage> answers = new ArrayList<>();
        try (var consumer = consumers.createConsumer("jobfinder.test", "")) {
            consumer.subscribe(List.of(Topics.READINGS));
            await().atMost(A_WHILE).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(message -> answers.add(messages.read(message.value(), ReadingMessage.class)));
                return answers.stream().anyMatch(answer -> answer.postingId() == id);
            });
        }
        return answers.stream().filter(answer -> answer.postingId() == id).toList();
    }

    private void claudeAnswers() {
        when(claudeClient.read(any(), any()))
                .thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, new TokenUsage(3000, 0, 1000, 500)));
    }
}
