package io.github.luigiiorio.jobfinder;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;

/** A real Kafka, only for the tests that need it. */
@TestConfiguration(proxyBeanMethods = false)
public class KafkaInDocker {

    // Same version as compose.yaml
    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer("apache/kafka:4.1.1");
    }
}
