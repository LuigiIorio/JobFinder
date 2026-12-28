package io.github.luigiiorio.jobfinder.message;

import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;

/**
 * How the parts of the app talk to each other: straight (DirectMessages) or through Kafka (KafkaMessages).
 * When send() comes back, the message is safe. If it is not, send() throws, and the sender tries again later.
 */
public interface Messages {

    /** From the collection to the reading. */
    void send(PostingMessage posting);

    /** From the reading to the site. */
    void send(ReadingMessage reading);
}
