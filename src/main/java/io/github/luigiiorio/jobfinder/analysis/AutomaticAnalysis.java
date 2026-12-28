package io.github.luigiiorio.jobfinder.analysis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Looks at the list of the reading every hour: that is also how failed attempts are tried again. It does not know the syncs,
 * it only comes some minutes after them. It runs on its own thread: a long analysis never delays a sync. It reads only new
 * postings: the old ones are read in blocks, by command (BlockReader), and until the last block is approved nothing starts here.
 */
@Component
class AutomaticAnalysis {

    private static final Logger log = LoggerFactory.getLogger(AutomaticAnalysis.class);

    private final AnalysisService analysisService;
    private final AutomaticReading automaticReading;
    private final ReadingOutbox readingOutbox;

    AutomaticAnalysis(AnalysisService analysisService, AutomaticReading automaticReading, ReadingOutbox readingOutbox) {
        this.analysisService = analysisService;
        this.automaticReading = automaticReading;
        this.readingOutbox = readingOutbox;
    }

    @Scheduled(cron = "${jobfinder.analysis.check-cron}", zone = "${jobfinder.sync.zone}")
    public void check() {
        Thread.ofVirtual().name("analysis").start(() -> {
            readingOutbox.sendNew(); // what could not be sent before, also with the automatic analysis off
            try {
                if (automaticReading.isOn()) {
                    analysisService.analyzeWaiting(Integer.MAX_VALUE);
                }
            } catch (RuntimeException e) {
                log.error("Analysis: the round broke off, it starts again at the next one", e);
            }
        });
    }
}
