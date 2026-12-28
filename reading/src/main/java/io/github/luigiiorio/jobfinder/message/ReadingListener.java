package io.github.luigiiorio.jobfinder.message;

import io.github.luigiiorio.jobfinder.analysis.ReadingList;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Gets the ads from the collection. */
@Component
class ReadingListener {

    private final Messages messages;
    private final ReadingList readingList;

    ReadingListener(Messages messages, ReadingList readingList) {
        this.messages = messages;
        this.readingList = readingList;
    }

    /** A message counts as received only when this ends well: if the service stops in the middle, it comes again. */
    @KafkaListener(id = "reading", groupId = "jobfinder.reading", topics = Topics.POSTINGS)
    void postingArrived(String message) {
        readingList.receive(messages.read(message, PostingMessage.class));
    }
}
