package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;

/**
 * What happened in one round.
 *
 * @param analyzed ads read, with their facts saved
 * @param reused   the same text was already read, so its facts were copied for free
 * @param failed   Claude's answer could not be used
 * @param noAnswer Claude did not answer
 * @param stopped  why the round ended early, null if it did not
 * @param dollars  what the round cost
 */
public record AnalysisSummary(String model, int analyzed, int reused, int failed, int noAnswer, String stopped, TokenUsage tokens,
                              BigDecimal dollars) {
}
