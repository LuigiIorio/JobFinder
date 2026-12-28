package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Has Claude read the new postings in one batch, some minutes after each download: it does not know the downloads, only their times.
 * That is also how failed attempts are tried again. The old postings are read in blocks, by command (BlockReader), and until the
 * last block is approved nothing starts here.
 */
@Component
class AutomaticAnalysis {

    private static final Logger log = LoggerFactory.getLogger(AutomaticAnalysis.class);

    private final BatchReader batchReader;
    private final ReadingRepository readingRepository;
    private final DailyLimit dailyLimit;
    private final RoundLock roundLock;
    private final AutomaticReading automaticReading;
    private final ReadingOutbox readingOutbox;

    AutomaticAnalysis(BatchReader batchReader, ReadingRepository readingRepository, DailyLimit dailyLimit, RoundLock roundLock,
                      AutomaticReading automaticReading, ReadingOutbox readingOutbox) {
        this.batchReader = batchReader;
        this.readingRepository = readingRepository;
        this.dailyLimit = dailyLimit;
        this.roundLock = roundLock;
        this.automaticReading = automaticReading;
        this.readingOutbox = readingOutbox;
    }

    /** What could not be sent to the site before, also with the automatic reading off. */
    @Scheduled(cron = "${jobfinder.analysis.check-cron}", zone = "${jobfinder.sync.zone}")
    void sendTheRest() {
        Thread.ofVirtual().name("outbox").start(readingOutbox::sendNew);
    }

    /** Only one batch is out at a time: if the one before is not back yet, these postings wait for the next download. */
    @Scheduled(cron = "${jobfinder.analysis.automatic-cron}", zone = "${jobfinder.sync.zone}")
    void readTheNewOnes() {
        if (!automaticReading.isOn()) {
            return;
        }
        try {
            roundLock.tryRun(() -> {
                if (batchReader.isOut()) {
                    log.warn("Automatic reading: the batch before is not back yet, nothing was sent");
                    return 0;
                }
                List<Long> waiting = readingRepository.findWaiting().stream().map(WaitingPosting::id).toList();
                int room = dailyLimit.left(Instant.now());
                int sent = batchReader.send(waiting, ReadingBatch.Purpose.NEW, null, room);
                log.info("Automatic reading: {} ads were waiting, {} left. Today there was room for {}", waiting.size(), sent, room);
                return sent;
            });
        } catch (RuntimeException e) {
            log.error("Automatic reading: nothing was sent, it tries again after the next download", e);
        }
    }
}
