package io.github.luigiiorio.jobfinder.sync;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks at startup and then every hour if some companies are behind, and syncs only those.
 * This one rule covers the two daily syncs, the retries after a failure and the catch-up after the app was off.
 */
@Component
@ConditionalOnProperty("jobfinder.sync.automatic")
public class DailySync {

    private static final Logger log = LoggerFactory.getLogger(DailySync.class);

    private final SyncService syncService;

    public DailySync(SyncService syncService) {
        this.syncService = syncService;
    }

    @Scheduled(initialDelay = 0) // once, right after startup and in the background
    @Scheduled(cron = "${jobfinder.sync.check-cron}", zone = "${jobfinder.sync.zone}")
    public void syncCompaniesBehind() {
        List<CompanySyncResult> results = syncService.syncDue();
        if (results.isEmpty()) {
            log.info("Automatic sync: no company to sync");
            return;
        }
        long failed = results.stream().filter(result -> result.error() != null).count();
        log.info("Automatic sync finished: {} companies, {} failed", results.size(), failed);
    }
}
