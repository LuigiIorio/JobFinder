package io.github.luigiiorio.jobfinder.sync;

/**
 * Published after every sync, even if no company was behind. The sync does not know who listens:
 * if the analysis is off or broken, the sync does not notice.
 */
public record SyncFinished() {
}
