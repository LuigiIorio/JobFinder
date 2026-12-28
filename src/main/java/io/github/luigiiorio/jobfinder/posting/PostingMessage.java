package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

/**
 * A posting as it is now, for whoever works on the postings: with its whole text, open or closed. It is a picture, not a
 * change, so receiving it twice does no harm.
 */
public record PostingMessage(Long id, String company, String title, String location, String description, String contentHash,
                             Instant publishedAt, boolean open) {

    static PostingMessage of(JobPosting posting) {
        return new PostingMessage(posting.getId(), posting.getCompany().getName(), posting.getTitle(), posting.getLocation(),
                posting.getDescription(), posting.getContentHash(), posting.getPublishedAt(), posting.isOpen());
    }

    /** What the sender writes down: a different text, a closing or a reopening is another version. */
    String version() {
        return open ? contentHash : contentHash + JobPosting.CLOSED;
    }
}
