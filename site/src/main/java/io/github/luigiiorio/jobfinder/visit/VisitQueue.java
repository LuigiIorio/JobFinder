package io.github.luigiiorio.jobfinder.visit;

import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Counting must never slow down or break the site: it happens here, one visit at a time, after the visitor already has the answer.
 * If the database does not answer or too many visits wait, some are not counted, and nobody notices.
 */
@Component
class VisitQueue {

    private static final Logger log = LoggerFactory.getLogger(VisitQueue.class);
    private static final int LONGEST = 1000;

    private final VisitService visits;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(LONGEST),
            Thread.ofPlatform().name("visits").daemon().factory(), new ThreadPoolExecutor.DiscardPolicy());

    VisitQueue(VisitService visits) {
        this.visits = visits;
    }

    void add(Visit visit) {
        worker.execute(() -> count(visit));
    }

    private void count(Visit visit) {
        try {
            visits.count(visit, Instant.now());
        } catch (RuntimeException e) {
            log.warn("A visit was not counted: {}", e.getClass().getSimpleName());
        }
    }

    /** At an update of the site, the visits that wait are still counted. */
    @PreDestroy
    void finish() throws InterruptedException {
        worker.shutdown();
        worker.awaitTermination(5, TimeUnit.SECONDS);
    }
}
