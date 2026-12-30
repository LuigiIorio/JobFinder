package io.github.luigiiorio.jobfinder;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/** An ad for the tests of the site. It comes in like the real ones: as the messages of the collection and of the reading. */
public record MadeUpAd(PostingMessage message) {

    private static final long N26 = 1;

    /** An open ad of N26 in Berlin, found by the app when it was published. */
    public static MadeUpAd of(long id, String title, Instant publishedAt) {
        return new MadeUpAd(new PostingMessage(id, N26, "N26", title, "Berlin", "<p>Text</p>", hash(title, "<p>Text</p>"),
                "https://example.com/" + id, null, publishedAt, publishedAt, publishedAt, null));
    }

    public MadeUpAd of(long companyId, String company) {
        return new MadeUpAd(new PostingMessage(message.id(), companyId, company, message.title(), message.location(), message.description(),
                message.contentHash(), message.url(), message.boardWorkMode(), message.publishedAt(), message.firstSeenAt(), message.lastSeenAt(),
                message.closedAt()));
    }

    public MadeUpAd withText(String html) {
        return new MadeUpAd(new PostingMessage(message.id(), message.companyId(), message.company(), message.title(), message.location(), html,
                hash(message.title(), html), message.url(), message.boardWorkMode(), message.publishedAt(), message.firstSeenAt(),
                message.lastSeenAt(), message.closedAt()));
    }

    /** @param url where "Apply" goes */
    public MadeUpAd at(String url) {
        return new MadeUpAd(new PostingMessage(message.id(), message.companyId(), message.company(), message.title(), message.location(),
                message.description(), message.contentHash(), url, message.boardWorkMode(), message.publishedAt(), message.firstSeenAt(),
                message.lastSeenAt(), message.closedAt()));
    }

    public MadeUpAd withWorkModeOnTheBoard(WorkMode workMode) {
        return new MadeUpAd(new PostingMessage(message.id(), message.companyId(), message.company(), message.title(), message.location(),
                message.description(), message.contentHash(), message.url(), workMode, message.publishedAt(), message.firstSeenAt(),
                message.lastSeenAt(), message.closedAt()));
    }

    public MadeUpAd closed(Instant closedAt) {
        return new MadeUpAd(new PostingMessage(message.id(), message.companyId(), message.company(), message.title(), message.location(),
                message.description(), message.contentHash(), message.url(), message.boardWorkMode(), message.publishedAt(),
                message.firstSeenAt(), message.lastSeenAt(), closedAt));
    }

    /** What the reading says after Claude has read this text. */
    public ReadingMessage read(Facts facts, Instant readAt) {
        return new ReadingMessage(message.id(), message.contentHash(), AnalysisStatus.DONE, message.contentHash(), facts,
                "claude-opus-5-6", "instructions", readAt);
    }

    public MadeUpAd arrivesIn(SiteCopy site) {
        site.receive(message);
        return this;
    }

    /** Without a database. */
    public JobPosting posting(Company company) {
        JobPosting posting = new JobPosting(message.id());
        posting.receive(message, company);
        return posting;
    }

    public Long id() {
        return message.id();
    }

    private static String hash(String title, String html) {
        return Integer.toHexString((title + html).hashCode());
    }
}
