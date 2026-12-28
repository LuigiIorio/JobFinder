package io.github.luigiiorio.jobfinder.analysis;

import io.github.luigiiorio.jobfinder.sync.SyncFinished;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Starts the analysis after every sync, so also at every hourly check: that is how failed attempts are tried again.
 * It runs on its own thread: a long analysis never delays the next sync. It reads only new postings: the old ones are read in
 * blocks, by command (BlockReader), and until the last block is approved nothing starts here.
 */
@Component
@ConditionalOnProperty("jobfinder.analysis.automatic")
public class AutomaticAnalysis {

    private static final Logger log = LoggerFactory.getLogger(AutomaticAnalysis.class);

    private final AnalysisService analysisService;
    private final AutomaticReading automaticReading;

    public AutomaticAnalysis(AnalysisService analysisService, AutomaticReading automaticReading) {
        this.analysisService = analysisService;
        this.automaticReading = automaticReading;
    }

    @EventListener
    public void start(SyncFinished event) {
        Thread.ofVirtual().name("analysis").start(() -> {
            try {
                if (!automaticReading.isOn()) {
                    log.info("Analysis: nothing started, the blocks of the old postings come first");
                    return;
                }
                analysisService.analyzeWaiting(Integer.MAX_VALUE);
            } catch (RuntimeException e) {
                log.error("Analysis: the round broke off, it starts again at the next one", e);
            }
        });
    }
}
