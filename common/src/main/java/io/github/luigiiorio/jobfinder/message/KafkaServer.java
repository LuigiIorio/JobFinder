package io.github.luigiiorio.jobfinder.message;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.AdminClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Recognizes a Kafka that was made again from zero, so nothing is lost with its disk. Every Kafka has an id of its own: a service that
 * sends messages keeps in its database (table kafka_server) the id of the one that got them. Another id means an empty Kafka,
 * and then everything must go again. The receivers do not mind a message that comes twice.
 */
@Component
public class KafkaServer {

    private static final Logger log = LoggerFactory.getLogger(KafkaServer.class);

    private final KafkaAdmin admin;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transaction;

    KafkaServer(KafkaAdmin admin, JdbcTemplate jdbcTemplate, TransactionTemplate transaction) {
        this.admin = admin;
        this.jdbcTemplate = jdbcTemplate;
        this.transaction = transaction;
    }

    /** To call before sending. If Kafka does not answer nothing changes: the sending that follows says it. */
    public void ifNew(Runnable markAllToSend) {
        String now;
        try {
            now = id();
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Kafka does not say which one it is: {}", e.toString());
            return;
        }
        List<String> before = jdbcTemplate.queryForList("SELECT id FROM kafka_server", String.class);
        if (before.equals(List.of(now))) {
            return;
        }
        log.info("Kafka is new, everything goes again: {} instead of {}", now, before);
        admin.initialize(); // the topics are not there yet
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("DELETE FROM kafka_server");
            jdbcTemplate.update("INSERT INTO kafka_server (id) VALUES (?)", now);
            markAllToSend.run();
        });
    }

    private String id() throws Exception {
        AdminClient client = AdminClient.create(admin.getConfigurationProperties());
        try {
            return client.describeCluster().clusterId().get(10, TimeUnit.SECONDS);
        } finally {
            client.close(Duration.ofSeconds(1)); // without a limit it waits for the answer that did not come, for minutes
        }
    }
}
