package io.github.luigiiorio.jobfinder.message;

import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Gets the companies and the ads from the collection, and what Claude found from the reading. Each kind has its own queue, so
 * they can arrive in any order (SiteCopy). A message counts as received only when its method ends well: if the site stops in
 * the middle, it comes again.
 */
@Component
class SiteListener {

    private static final String SITE = "jobfinder.site";

    private final Messages messages;
    private final SiteCopy copy;

    SiteListener(Messages messages, SiteCopy copy) {
        this.messages = messages;
        this.copy = copy;
    }

    @KafkaListener(id = "site-companies", groupId = SITE + ".companies", topics = Topics.COMPANIES)
    void companyArrived(String message) {
        copy.receive(messages.read(message, CompanyMessage.class));
    }

    @KafkaListener(id = "site-postings", groupId = SITE + ".postings", topics = Topics.POSTINGS)
    void postingArrived(String message) {
        copy.receive(messages.read(message, PostingMessage.class));
    }

    @KafkaListener(id = "site-readings", groupId = SITE + ".readings", topics = Topics.READINGS)
    void readingArrived(String message) {
        copy.receive(messages.read(message, ReadingMessage.class));
    }
}
