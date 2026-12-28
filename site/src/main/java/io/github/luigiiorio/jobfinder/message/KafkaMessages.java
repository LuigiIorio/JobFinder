package io.github.luigiiorio.jobfinder.message;

import java.util.concurrent.ExecutionException;

import io.github.luigiiorio.jobfinder.analysis.AnalysisUpdater;
import io.github.luigiiorio.jobfinder.analysis.ReadingList;
import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Through Kafka. The key of a message is the id of the posting: Kafka keeps the messages of one posting in order, and
 * keeps the last one forever (KafkaConfiguration).
 */
@Component
@ConditionalOnProperty("jobfinder.kafka.enabled")
class KafkaMessages implements Messages {

    private final KafkaTemplate<String, String> kafka;
    private final ReadingList readingList;
    private final AnalysisUpdater analysisUpdater;
    private final JsonMapper json = new JsonMapper();

    KafkaMessages(KafkaTemplate<String, String> kafka, ReadingList readingList, AnalysisUpdater analysisUpdater) {
        this.kafka = kafka;
        this.readingList = readingList;
        this.analysisUpdater = analysisUpdater;
    }

    @Override
    public void send(PostingMessage posting) {
        send(KafkaConfiguration.POSTINGS, posting.id(), posting);
    }

    @Override
    public void send(ReadingMessage reading) {
        send(KafkaConfiguration.READINGS, reading.postingId(), reading);
    }

    /** Waits until Kafka says that it has the message. */
    private void send(String topic, Long postingId, Object message) {
        try {
            kafka.send(topic, postingId.toString(), json.writeValueAsString(message)).get();
        } catch (ExecutionException e) {
            throw new IllegalStateException("Kafka did not take the message: " + e.getCause().getMessage(), e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Stopped while waiting for Kafka", e);
        }
    }

    // The names of the groups and of the topics start with "jobfinder.": the key of Confluent can use only those
    // A message counts as received only when the method ends well: if the app stops in the middle, it comes again

    @KafkaListener(id = "reading", groupId = "jobfinder.reading", topics = KafkaConfiguration.POSTINGS)
    void postingArrived(String message) {
        readingList.receive(json.readValue(message, PostingMessage.class));
    }

    @KafkaListener(id = "site", groupId = "jobfinder.site", topics = KafkaConfiguration.READINGS)
    void readingArrived(String message) {
        analysisUpdater.receive(json.readValue(message, ReadingMessage.class));
    }
}
