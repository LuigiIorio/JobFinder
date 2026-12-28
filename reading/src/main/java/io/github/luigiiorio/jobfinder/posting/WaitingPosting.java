package io.github.luigiiorio.jobfinder.posting;

/**
 * An open posting that Claude still has to read. Without its text, which is long.
 *
 * @param readBefore an older text of it was read
 */
public record WaitingPosting(Long id, String title, boolean readBefore) {
}
