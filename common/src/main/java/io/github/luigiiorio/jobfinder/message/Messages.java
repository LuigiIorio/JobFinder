package io.github.luigiiorio.jobfinder.message;

import java.util.concurrent.ExecutionException;

import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * How a service tells something to the others, through Kafka. When send() comes back, the message is safe. If it is not,
 * send() throws, and the sender tries again later.
 * The key of a message is the id of the thing it is about: Kafka keeps the messages about one thing in order, and keeps the
 * last one forever (KafkaConfiguration).
 */
@Component
public class Messages {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json = new JsonMapper();

    Messages(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    public void send(CompanyMessage company) {
        send(Topics.COMPANIES, company.id(), company);
    }

    public void send(PostingMessage posting) {
        send(Topics.POSTINGS, posting.id(), posting);
    }

    public void send(ReadingMessage reading) {
        send(Topics.READINGS, reading.postingId(), reading);
    }

    /** What a message says. Whoever receives it gets exactly what was sent. */
    public <T> T read(String message, Class<T> type) {
        return json.readValue(message, type);
    }

    /** Waits until Kafka says that it has the message. */
    private void send(String topic, Long id, Object message) {
        try {
            kafka.send(topic, id.toString(), json.writeValueAsString(message)).get();
        } catch (ExecutionException e) {
            throw new IllegalStateException("Kafka did not take the message: " + e.getCause().getMessage(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Stopped while waiting for Kafka", e);
        }
    }
}
