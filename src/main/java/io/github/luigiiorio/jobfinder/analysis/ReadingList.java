package io.github.luigiiorio.jobfinder.analysis;

import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts the postings that arrive in the list of the reading. Kafka gives them in order of arrival, but the newest must be
 * read first, and only some every day: so the messages are not read straight from Kafka, the list decides.
 */
@Component
public class ReadingList {

    private final ReadingRepository readingRepository;

    ReadingList(ReadingRepository readingRepository) {
        this.readingRepository = readingRepository;
    }

    @Transactional
    public void receive(PostingMessage posting) {
        readingRepository.findToChange(posting.id()).ifPresentOrElse(
                reading -> reading.receive(posting),
                () -> readingRepository.save(new Reading(posting)));
    }
}
