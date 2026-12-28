package io.github.luigiiorio.jobfinder.posting;

import java.util.List;
import java.util.function.Consumer;

import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Sends the postings that are new, changed, closed or reopened, and how the sync of the companies went. Every row counts its
 * changes, and next to that there is the last change that was sent, written only after the message is safe: if something stops
 * in the middle, the two numbers are still different and it goes at the next run. It can go twice, never get lost.
 */
@Component
public class Outbox {

    private static final Logger log = LoggerFactory.getLogger(Outbox.class);

    private final CompanyRepository companyRepository;
    private final JobPostingRepository jobPostingRepository;
    private final Messages messages;
    private final KafkaServer kafkaServer;

    public Outbox(CompanyRepository companyRepository, JobPostingRepository jobPostingRepository, Messages messages,
            KafkaServer kafkaServer) {
        this.companyRepository = companyRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.messages = messages;
        this.kafkaServer = kafkaServer;
    }

    /** After every sync, also when there was nothing to sync. */
    public void sendChanged() {
        kafkaServer.ifNew(() -> {
            companyRepository.markAllToSend();
            jobPostingRepository.markAllToSend();
        });
        if (send("companies", companyRepository.findToSend(), this::sendCompany)) {
            send("postings", jobPostingRepository.findToSend(), this::sendPosting);
        }
    }

    /** False if Kafka does not take the messages. A problem here is not a problem of the sync: what was downloaded is already saved. */
    private static boolean send(String what, List<Long> toSend, Consumer<Long> sender) {
        int sent = 0;
        try {
            for (Long id : toSend) {
                sender.accept(id);
                sent++;
            }
        } catch (RuntimeException e) {
            log.error("Messages: {} {} sent, {} not sent, they go at the next run", sent, what, toSend.size() - sent, e);
            return false;
        }
        if (sent > 0) {
            log.info("Messages: {} {} sent", sent, what);
        }
        return true;
    }

    private void sendCompany(Long id) {
        Company company = companyRepository.findById(id).orElseThrow();
        messages.send(company.message());
        companyRepository.markSent(id, company.getChanges());
    }

    private void sendPosting(Long id) {
        JobPosting posting = jobPostingRepository.findWithCompany(id);
        messages.send(posting.message());
        jobPostingRepository.markSent(id, posting.getChanges());
    }
}
