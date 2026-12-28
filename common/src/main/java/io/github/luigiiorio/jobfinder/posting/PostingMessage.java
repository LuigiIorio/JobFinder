package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

/**
 * A posting as it is now, for whoever works on the postings: with its whole text, open or closed. It is a picture, not a
 * change, so receiving it twice does no harm.
 *
 * @param contentHash   which version of the text this is: title, location and description
 * @param boardWorkMode what the company chose in the form of its job board, null if there is nothing
 * @param lastSeenAt    when it was on the job board. An open one is there at every sync that works, so CompanyMessage says the rest
 * @param closedAt      null while the posting is open
 */
public record PostingMessage(Long id, Long companyId, String company, String title, String location, String description,
                             String contentHash, String url, WorkMode boardWorkMode, Instant publishedAt, Instant firstSeenAt,
                             Instant lastSeenAt, Instant closedAt) {

    public boolean open() {
        return closedAt == null;
    }
}
