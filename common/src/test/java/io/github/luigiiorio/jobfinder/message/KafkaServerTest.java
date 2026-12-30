package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Map;

import org.apache.kafka.clients.admin.AdminClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaAdmin;

class KafkaServerTest {

    /** Worse than a Kafka that is off: it takes the connection and never says anything. The service must go on all the same. */
    @Test
    void aKafkaThatNeverAnswersDoesNotStopTheService() throws IOException {
        try (ServerSocket silent = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            KafkaAdmin admin = new KafkaAdmin(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, "127.0.0.1:" + silent.getLocalPort()));
            KafkaServer kafkaServer = new KafkaServer(admin, null, null); // it does not get to the database

            assertTimeoutPreemptively(Duration.ofSeconds(20),
                    () -> kafkaServer.ifNew(() -> fail("Nobody said that this Kafka is new")));
        }
    }
}
