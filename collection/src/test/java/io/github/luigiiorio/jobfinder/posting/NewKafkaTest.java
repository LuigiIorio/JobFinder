package io.github.luigiiorio.jobfinder.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.luigiiorio.jobfinder.KafkaInDocker;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.message.Topics;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;

/** Kafka was lost with its disk, and a new empty one took its place: everything goes again, closed ads too, and only once. */
@SpringBootTest(properties = "spring.kafka.consumer.group-id=jobfinder.test")
@Import({TestcontainersConfiguration.class, KafkaInDocker.class})
class NewKafkaTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    Outbox outbox;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    KafkaAdmin admin;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @Test
    void whatTheOldOneHadGoesAgainToTheNewOne() throws Exception {
        Long open = save("1", false);
        Long closed = save("2", true);
        jdbcTemplate.update("INSERT INTO kafka_server (id) VALUES ('the old one')");
        jdbcTemplate.update("UPDATE job_posting SET changes_sent = changes"); // the old one had them all

        outbox.sendChanged();

        assertThat(messagesInKafka()).containsExactlyInAnyOrder(open.toString(), closed.toString());
        assertThat(jobPostingRepository.findToSend()).isEmpty();
        assertThat(cleanupOf(Topics.POSTINGS)).isEqualTo(TopicConfig.CLEANUP_POLICY_COMPACT); // or the ads would go away after a week

        jdbcTemplate.update("UPDATE job_posting SET changes_sent = changes_sent - 1 WHERE id = ?", open);
        outbox.sendChanged(); // the same Kafka: only what changed
        assertThat(jobPostingRepository.findToSend()).isEmpty();
        assertThat(jdbcTemplate.queryForList("SELECT id FROM kafka_server", String.class)).hasSize(1).doesNotContain("the old one");
        assertThat(count()).isEqualTo(3);
    }

    private Long save(String id, boolean closed) {
        JobPosting posting = new JobPosting(companyRepository.findAll().getFirst(), id,
                new PostingContent("Backend Developer", "Berlin, Germany", "text " + id, "https://example.com/1", NOW, null), NOW);
        if (closed) {
            posting.close(NOW);
        }
        return jobPostingRepository.save(posting).getId();
    }

    private Set<String> messagesInKafka() {
        Set<String> keys = new HashSet<>();
        try (var consumer = consumers.createConsumer("jobfinder.test", "")) {
            consumer.subscribe(List.of(Topics.POSTINGS));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(message -> keys.add(message.key()));
                return keys.size() == 2;
            });
        }
        return keys;
    }

    private long count() throws Exception {
        try (AdminClient client = AdminClient.create(admin.getConfigurationProperties())) {
            var partition = new TopicPartition(Topics.POSTINGS, 0);
            return client.listOffsets(Map.of(partition, OffsetSpec.latest())).all().get()
                    .get(partition).offset();
        }
    }

    private String cleanupOf(String topic) throws Exception {
        try (AdminClient client = AdminClient.create(admin.getConfigurationProperties())) {
            ConfigResource resource = new ConfigResource(ConfigResource.Type.TOPIC, topic);
            return client.describeConfigs(List.of(resource)).all().get().get(resource).get(TopicConfig.CLEANUP_POLICY_CONFIG).value();
        }
    }
}
