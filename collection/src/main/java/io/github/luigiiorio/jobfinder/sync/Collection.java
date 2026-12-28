package io.github.luigiiorio.jobfinder.sync;

import java.util.List;

import io.github.luigiiorio.jobfinder.posting.Outbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * All the work of this service, once: syncs only the companies that are behind, then sends what changed. Online a clock starts
 * the service every hour, so this one rule covers the two daily syncs, the retries after a failure, the messages that
 * could not leave and the catch-up after a stop.
 */
@Component
@ConditionalOnProperty("jobfinder.sync.automatic")
class Collection implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(Collection.class);

    private final SyncService syncService;
    private final Outbox outbox;
    private final boolean everything;

    Collection(SyncService syncService, Outbox outbox, @Value("${jobfinder.sync.everything}") boolean everything) {
        this.syncService = syncService;
        this.outbox = outbox;
        this.everything = everything;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        List<CompanySyncResult> synced = everything ? syncService.syncAll() : syncService.syncDue();
        outbox.sendChanged();
        // An alarm counts this line (infra/5-services.yaml): if it does not come for 3 hours, the collection is not working
        log.info("Collection finished: {} companies synced", synced.size());
    }
}
