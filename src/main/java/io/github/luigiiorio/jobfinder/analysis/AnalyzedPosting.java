package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/** An open posting with its facts, without the text of the ad, which is long. */
public record AnalyzedPosting(Analysis analysis, AnalysisStatus status, String title, String url, Instant publishedAt,
                              Instant firstSeenAt, Instant lastSeenAt, String company, Instant companyFirstSyncedAt,
                              Instant companySyncedAt, Instant companyFailingSince) {

    /** False if it was already on the job board when its company was added to the list. */
    public boolean foundAfterFirstSync() {
        return companyFirstSyncedAt != null && firstSeenAt.isAfter(companyFirstSyncedAt);
    }

    /**
     * Since when the job is new: when the app found it, because the published date can be years old if the company
     * reuses an ad. With a company just added everything is found today, so there the published date counts.
     */
    public Instant newSince() {
        return foundAfterFirstSync() ? firstSeenAt : publishedAt;
    }
}
