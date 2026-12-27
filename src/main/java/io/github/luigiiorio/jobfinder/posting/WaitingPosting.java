package io.github.luigiiorio.jobfinder.posting;

/** An open posting that Claude still has to read. Without its text, which is long. */
public record WaitingPosting(Long id, String title) {
}
