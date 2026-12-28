package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.PostingOutbox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

/** The same path of an ad as online with the switch on: collection, Kafka, reading, Kafka, site. With a real Kafka. */
@SpringBootTest(properties = {"jobfinder.kafka.enabled=true",
        // Shorter waits than the real ones, for the test with Kafka down
        "spring.kafka.producer.properties.max.block.ms=2000", "spring.kafka.producer.properties.request.timeout.ms=2000",
        "spring.kafka.producer.properties.delivery.timeout.ms=3000"})
@Import({TestcontainersConfiguration.class, KafkaDeliveryTest.KafkaInDocker.class})
@ExtendWith(OutputCaptureExtension.class)
class KafkaDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");
    private static final Duration A_WHILE = Duration.ofSeconds(30);

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaInDocker {

        // Same version as compose.yaml
        @Bean
        @ServiceConnection
        KafkaContainer kafkaContainer() {
            return new KafkaContainer("apache/kafka:4.1.1");
        }
    }

    @Autowired
    PostingOutbox postingOutbox;

    @Autowired
    ReadingOutbox readingOutbox;

    @Autowired
    AnalysisService analysisService;

    @Autowired
    ReadingRepository readingRepository;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    Messages messages;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    KafkaContainer kafkaContainer;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        readingRepository.deleteAll();
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void anAdIsReadAndItsFactsComeBack() {
        Long id = save("1");
        claudeAnswers();

        postingOutbox.sendChanged();
        awaitReading(id);
        assertThat(analysisService.analyzeWaiting(10).analyzed()).isEqualTo(1);

        awaitStatus(id, AnalysisStatus.DONE);
        Facts shown = transactionTemplate.execute(status -> analysisRepository.findByJobPostingId(id).orElseThrow().facts());
        assertThat(shown).isEqualTo(readingRepository.findById(id).orElseThrow().getFacts());
        assertThat(shown.minYears()).isEqualTo(2);
        assertThat(readingRepository.findToSend()).isEmpty();
    }

    @Test
    void theSameMessagesTwiceAreNotReadNorPaidTwice() {
        Long id = save("1");
        claudeAnswers();
        postingOutbox.sendChanged();
        awaitReading(id);
        analysisService.analyzeWaiting(10);
        awaitStatus(id, AnalysisStatus.DONE);

        Reading reading = readingRepository.findById(id).orElseThrow();
        messages.send(new PostingMessage(id, reading.getCompany(), reading.getTitle(), reading.getLocation(),
                reading.getDescription(), reading.getContentHash(), NOW, true));
        messages.send(reading.message());
        Long second = sendAnother("2");
        awaitReading(second);

        assertThat(readingRepository.findById(id).orElseThrow().getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(analysisService.analyzeWaiting(10).analyzed()).isEqualTo(1); // only the second ad
        verify(claudeClient, times(2)).read(any(), any());
        // The answer of the second ad travels behind the repeated messages: when it is here, they have all arrived
        awaitStatus(second, AnalysisStatus.DONE);
        assertThat(analysisRepository.count()).isEqualTo(2);
    }

    @Test
    void aMessageThatCannotBeReadIsLeftOutAndTheNextOnesArrive(CapturedOutput output) {
        kafka.send("jobfinder.postings", "7", "this is not a posting").join();

        awaitReading(sendAnother("1"));

        assertThat(output).contains("Message left out, topic jobfinder.postings, posting 7");
    }

    @Test
    void withKafkaDownTheAdsWaitAndGoWhenItIsBack(CapturedOutput output) {
        Long id = save("1");
        kafkaContainer.getDockerClient().pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        try {
            postingOutbox.sendChanged();

            assertThat(output).contains("Postings: 0 sent, 1 not sent, they go at the next check");
            assertThat(jobPostingRepository.findToSend()).containsExactly(id);
        } finally {
            kafkaContainer.getDockerClient().unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }

        await().atMost(A_WHILE).untilAsserted(() -> {
            postingOutbox.sendChanged();
            assertThat(jobPostingRepository.findToSend()).isEmpty();
        });
        awaitReading(id);
    }

    private Long sendAnother(String number) {
        Long id = save(number);
        postingOutbox.sendChanged();
        return id;
    }

    private void awaitReading(Long id) {
        await().atMost(A_WHILE).until(() -> readingRepository.existsById(id));
    }

    private void awaitStatus(Long id, AnalysisStatus status) {
        await().atMost(A_WHILE).until(() -> jobPostingRepository.findById(id).orElseThrow().getAnalysisStatus() == status
                && analysisRepository.findByJobPostingId(id).isPresent());
    }

    private void claudeAnswers() {
        when(claudeClient.read(any(), any()))
                .thenReturn(new ClaudeClient.Answer(TestAnswers.good(), null, new TokenUsage(3000, 0, 1000, 500)));
    }

    private Long save(String number) {
        return jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), number,
                new PostingContent("Backend Developer", "Berlin, Germany", TestAnswers.AD + "<p>Job " + number + "</p>",
                        "https://example.com/" + number, NOW, null), NOW)).getId();
    }
}
