package io.github.luigiiorio.jobfinder.sync;

/**
 * Published after every sync, even if no company was behind. The sync does not know who listens
 * (PostingOutbox): if the postings cannot be sent, the sync does not notice.
 */
public record SyncFinished() {
}
