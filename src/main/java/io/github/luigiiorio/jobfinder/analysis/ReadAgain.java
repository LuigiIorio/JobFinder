package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Reads again the open postings that were read with older instructions. Only by command. Until the new answer is good, the
 * site shows the old one. What was read again is not paid twice: the same command goes on with what is left.
 */
@Service
public class ReadAgain {

    private static final Logger log = LoggerFactory.getLogger(ReadAgain.class);

    private final AnalysisRepository analysisRepository;
    private final AnalysisService analysisService;
    private final RoundLock roundLock;
    private final ClaudeModel model;
    private final BigDecimal maxDollars;
    private volatile boolean running;
    private volatile AnalysisSummary last;

    ReadAgain(AnalysisRepository analysisRepository, AnalysisService analysisService, RoundLock roundLock,
              @Value("${jobfinder.analysis.model}") String model,
              @Value("${jobfinder.analysis.again.max-dollars}") BigDecimal maxDollars) {
        this.analysisRepository = analysisRepository;
        this.analysisService = analysisService;
        this.roundLock = roundLock;
        this.model = ClaudeModel.withId(model);
        this.maxDollars = maxDollars;
    }

    /**
     * @param toRead          how many postings were read with older instructions
     * @param expectedDollars what they should cost
     * @param maxDollars      one command stops before spending more than this
     * @param last            how the last command ended, null if there was none since the app started
     */
    public record Status(boolean running, int toRead, BigDecimal expectedDollars, BigDecimal maxDollars, AnalysisSummary last) {
    }

    public Status status() {
        int toRead = toRead().size();
        return new Status(running, toRead, BlockReader.expected(toRead), maxDollars, last);
    }

    /** It answers at once: reading 100 postings takes some minutes. */
    public Status start() {
        List<Long> toRead = toRead();
        if (toRead.isEmpty()) {
            throw new BlockRefused("No ad to read again: all of them were read with the instructions of today");
        }
        CompletableFuture<Boolean> started = new CompletableFuture<>();
        Thread.ofVirtual().name("read-again").start(() -> {
            try {
                started.complete(roundLock.tryRun(() -> {
                    running = true;
                    started.complete(true);
                    last = analysisService.readAgain(toRead, new UpTo(maxDollars));
                    return true;
                }).orElse(false));
            } catch (RuntimeException e) {
                log.error("Reading again: it broke off, the same command goes on from there", e);
                started.completeExceptionally(e);
            } finally {
                running = false;
            }
        });
        if (!started.join()) {
            throw new BlockRefused("Claude is already reading: wait for the end");
        }
        return status();
    }

    private List<Long> toRead() {
        return analysisRepository.findReadWithOtherInstructions(Instructions.HASH);
    }

    private class UpTo implements Allowance {

        private final BigDecimal max;
        private BigDecimal spent = BigDecimal.ZERO;

        UpTo(BigDecimal max) {
            this.max = max;
        }

        @Override
        public String reached() {
            return spent.add(QualityReader.AN_EXPENSIVE_READING).compareTo(max) <= 0 ? null
                    : "the next reading could go over " + max.stripTrailingZeros().toPlainString() + " dollars";
        }

        @Override
        public void paid(TokenUsage usage) {
            spent = spent.add(costOf(usage, model));
        }
    }
}
