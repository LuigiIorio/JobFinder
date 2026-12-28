package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.sync.SyncFinished;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Sends the postings that are new, changed, closed or reopened. Next to each posting there is the last version that was
 * sent, written only after the message is safe: if something stops in the middle, the posting is still different and goes
 * at the next check. It can go twice, never get lost.
 */
@Component
public class PostingOutbox {

    private static final Logger log = LoggerFactory.getLogger(PostingOutbox.class);

    private final JobPostingRepository jobPostingRepository;
    private final Messages messages;

    public PostingOutbox(JobPostingRepository jobPostingRepository, Messages messages) {
        this.jobPostingRepository = jobPostingRepository;
        this.messages = messages;
    }

    /** After every sync and at every hourly check, also when there was nothing to sync. A problem here is not a problem of the sync. */
    @EventListener(SyncFinished.class)
    public void sendChanged() {
        List<Long> toSend = jobPostingRepository.findToSend();
        int sent = 0;
        try {
            for (Long id : toSend) {
                PostingMessage message = PostingMessage.of(jobPostingRepository.findWithCompany(id));
                messages.send(message);
                jobPostingRepository.markSent(id, message.version());
                sent++;
            }
        } catch (RuntimeException e) {
            log.error("Postings: {} sent, {} not sent, they go at the next check", sent, toSend.size() - sent, e);
            return;
        }
        if (sent > 0) {
            log.info("Postings: {} sent to the reading", sent);
        }
    }
}
