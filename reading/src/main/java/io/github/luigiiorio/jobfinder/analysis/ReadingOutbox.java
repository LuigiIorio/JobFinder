package io.github.luigiiorio.jobfinder.analysis;

import io.github.luigiiorio.jobfinder.message.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Sends what came out of the readings. Like Outbox in the collection: a result is written down as sent only after the message is safe,
 * so it can go twice, never get lost.
 */
@Component
class ReadingOutbox {

    private static final Logger log = LoggerFactory.getLogger(ReadingOutbox.class);

    private final ReadingRepository readingRepository;
    private final Messages messages;

    ReadingOutbox(ReadingRepository readingRepository, Messages messages) {
        this.readingRepository = readingRepository;
        this.messages = messages;
    }

    /** A problem here never stops a round: what Claude said is already saved and paid. */
    void sendNew() {
        try {
            for (Long postingId : readingRepository.findToSend()) {
                Reading reading = readingRepository.findById(postingId).orElseThrow();
                messages.send(reading.message());
                readingRepository.markSent(postingId, reading.getResults());
            }
        } catch (RuntimeException e) {
            log.error("Readings: not all of them were sent, they go with the next one or at the next check", e);
        }
    }
}
