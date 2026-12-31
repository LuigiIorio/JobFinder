package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * A posting as a job board returns it. Any field can be missing: the sync checks it before saving.
 * country is the ISO code of the first place. Only Lever sends it, and it is used only to filter, never saved.
 * Greenhouse does not send the work mode. This one is saved.
 */
public record FetchedPosting(String externalId, String title, String location, String country, String description,
                             String url, Instant publishedAt, WorkMode workMode) {

    /** PostgreSQL refuses the null character, and with it all the postings of the company. It cannot be seen, so nobody misses it. */
    public FetchedPosting {
        externalId = withoutNull(externalId);
        title = withoutNull(title);
        location = withoutNull(location);
        country = withoutNull(country);
        description = withoutNull(description);
        url = withoutNull(url);
    }

    private static String withoutNull(String text) {
        return text == null ? null : text.replace("\0", "");
    }

    /** For a job that is left out because of its title: only the title and the place are still needed. */
    FetchedPosting withoutText() {
        return new FetchedPosting(externalId, title, location, country, null, url, publishedAt, workMode);
    }

    PostingContent content() {
        return new PostingContent(title, location, description, url, publishedAt, workMode);
    }
}
