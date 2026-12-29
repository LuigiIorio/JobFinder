package io.github.luigiiorio.jobfinder.sync;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.posting.Outbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * All the work of this service, once: syncs only the companies that are behind, and sends what changed. Online a clock starts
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
        List<CompanySyncResult> synced = new ArrayList<>();
        // The slow job boards take half an hour: the new ads of the others are on the site before
        for (Predicate<JobBoard> jobBoards : List.<Predicate<JobBoard>>of(jobBoard -> !jobBoard.isSlow(), JobBoard::isSlow)) {
            synced.addAll(everything ? syncService.syncAll(jobBoards) : syncService.syncDue(jobBoards));
            outbox.sendChanged();
        }
        logMemory(Path.of("/proc/self/status"));
        // An alarm counts this line (infra/5-services.yaml): if it does not come for 3 hours, the collection is not working
        log.info("Collection finished: {} companies synced", synced.size());
    }

    /** The most memory it needed, out of the 1,024 MB it has online: AWS does not write it for a service that turns itself off. */
    static void logMemory(Path status) {
        try (Stream<String> lines = Files.lines(status)) {
            lines.filter(line -> line.matches("VmHWM:\\s*\\d+ kB")).map(line -> Long.parseLong(line.replaceAll("\\D", "")))
                    .forEach(kilobytes -> log.info("Memory: {} MB at most", kilobytes / 1024));
        } catch (IOException | UncheckedIOException e) {
            log.debug("This system does not say how much memory was used"); // Windows
        }
    }
}
