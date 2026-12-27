package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;

/**
 * What happened in one round. failed: Claude's answer could not be used. noAnswer: Claude did not answer.
 * stopped says why the round ended early, null if it did not.
 */
public record AnalysisSummary(String model, int analyzed, int failed, int noAnswer, String stopped,
                              TokenUsage tokens, BigDecimal dollars) {
}
