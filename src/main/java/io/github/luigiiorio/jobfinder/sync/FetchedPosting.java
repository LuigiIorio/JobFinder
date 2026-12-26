package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.PostingContent;

/** A posting as a job board returns it. Any field can be missing: the sync checks it before saving. */
public record FetchedPosting(String externalId, String title, String location, String description, String url,
                             Instant publishedAt) {

    PostingContent content() {
        return new PostingContent(title, location, description, url, publishedAt);
    }
}
