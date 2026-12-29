package io.github.luigiiorio.jobfinder;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/** An ad for the tests of the reading. It comes in like the real ones: as a message of the collection. */
public final class MadeUpAd {

    private MadeUpAd() {
    }

    /** An open ad of N26 in Berlin. The hash says which version of the text this is. */
    public static PostingMessage of(long id, String title, String html, Instant publishedAt) {
        return of(id, title, "Berlin, Germany", html, publishedAt);
    }

    public static PostingMessage of(long id, String title, String location, String html, Instant publishedAt) {
        return new PostingMessage(id, 1L, "N26", title, location, html, Integer.toHexString((title + html).hashCode()),
                "https://example.com/" + id, null, publishedAt, publishedAt, publishedAt, null);
    }

    public static PostingMessage withWorkModeOnTheBoard(PostingMessage ad, WorkMode workMode) {
        return new PostingMessage(ad.id(), ad.companyId(), ad.company(), ad.title(), ad.location(), ad.description(), ad.contentHash(),
                ad.url(), workMode, ad.publishedAt(), ad.firstSeenAt(), ad.lastSeenAt(), ad.closedAt());
    }

    public static PostingMessage closed(PostingMessage ad) {
        return new PostingMessage(ad.id(), ad.companyId(), ad.company(), ad.title(), ad.location(), ad.description(), ad.contentHash(),
                ad.url(), ad.boardWorkMode(), ad.publishedAt(), ad.firstSeenAt(), ad.lastSeenAt(), ad.lastSeenAt());
    }
}
