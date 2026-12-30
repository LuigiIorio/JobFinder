package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.StreamSupport;

import io.github.luigiiorio.jobfinder.KafkaInDocker;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.Outbox;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.sync.SyncService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.testcontainers.kafka.KafkaContainer;

/** The ads leave through a real Kafka, also when it was down for a while. */
@SpringBootTest(properties = {"spring.kafka.admin.auto-create=true", "spring.kafka.consumer.group-id=jobfinder.test",
        // Shorter waits than the real ones
        "spring.kafka.producer.properties.max.block.ms=2000", "spring.kafka.producer.properties.request.timeout.ms=2000",
        "spring.kafka.producer.properties.delivery.timeout.ms=3000"})
@Import({TestcontainersConfiguration.class, KafkaInDocker.class})
@ExtendWith(OutputCaptureExtension.class)
class KafkaDownTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    Outbox outbox;

    @Autowired
    Messages messages;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @Autowired
    KafkaContainer kafkaContainer;

    @AfterEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
    }

    @Test
    void withKafkaDownTheAdsWaitAndGoWhenItIsBack(CapturedOutput output) {
        outbox.sendChanged(); // the companies that the migrations changed
        String longest = "€".repeat(SyncService.LONGEST_TEXT); // 3 bytes each: Kafka takes also the biggest ad that we save
        JobPosting posting = jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), "1",
                new PostingContent("Backend Developer", "Berlin, Germany", longest, "https://example.com/1", NOW, null), NOW));
        kafkaContainer.getDockerClient().pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        try {
            outbox.sendChanged();
            assertThat(output).contains("Messages: 0 postings sent, 1 not sent, they go at the next run");
            assertThat(jobPostingRepository.findToSend()).containsExactly(posting.getId());
        } finally {
            kafkaContainer.getDockerClient().unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            outbox.sendChanged();
            assertThat(jobPostingRepository.findToSend()).isEmpty();
        });

        ConsumerRecord<String, String> last = received().getLast();
        assertThat(last.key()).isEqualTo(posting.getId().toString());
        assertThat(messages.read(last.value(), PostingMessage.class))
                .isEqualTo(jobPostingRepository.findWithCompany(posting.getId()).message());
    }

    private List<ConsumerRecord<String, String>> received() {
        try (var consumer = consumers.createConsumer()) {
            consumer.subscribe(List.of(Topics.POSTINGS));
            for (int i = 0; i < 20; i++) {
                List<ConsumerRecord<String, String>> records = StreamSupport.stream(consumer.poll(Duration.ofSeconds(1)).spliterator(), false).toList();
                if (!records.isEmpty()) {
                    return records;
                }
            }
            return List.of();
        }
    }
}
