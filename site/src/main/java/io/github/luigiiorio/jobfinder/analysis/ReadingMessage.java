package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/**
 * How the reading of a posting is now, for whoever shows it. Like PostingMessage it is a picture: receiving it twice does no harm.
 *
 * @param contentHash which version of the text the status is about
 * @param readHash    which version of the text the facts are about, null if there are no facts. It can be an older one
 */
public record ReadingMessage(Long postingId, String contentHash, AnalysisStatus status, int attempts, String error,
                             String readHash, Facts facts, String model, String instructionsHash, Instant readAt) {
}
