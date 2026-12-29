package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * A posting with its facts, without the text of the ad, which is long.
 *
 * @param companyId     a company that uses two job boards has two numbers and one name
 * @param boardWorkMode what the company chose in the form of its job board, null if there is nothing
 * @param boardLocation the place in the words of the job board
 */
public record AnalyzedPosting(Long id, Analysis analysis, AnalysisStatus status, String title, String url, Instant publishedAt,
                              Instant lastSeenAt, Long companyId, String company, Instant companySyncedAt, Instant companyFailingSince, WorkMode boardWorkMode, String boardLocation) {

    public static AnalyzedPosting of(Analysis analysis) {
        JobPosting posting = analysis.getJobPosting();
        Company company = posting.getCompany();
        return new AnalyzedPosting(posting.getId(), analysis, posting.getAnalysisStatus(), posting.getTitle(), posting.getUrl(),
                posting.getPublishedAt(), posting.getLastSeenAt(), company.getId(), company.getName(),
                company.getLastSyncedAt(), company.getFailingSince(),
                posting.getBoardWorkMode(), posting.getLocation());
    }

    /** The text of the ad wins. The field of the job board counts only when the text does not say it. */
    public WorkMode workMode() {
        return analysis.getWorkMode() != null ? analysis.getWorkMode() : boardWorkMode;
    }

    public boolean workModeOnlyOnTheBoard() {
        return analysis.getWorkMode() == null && boardWorkMode != null;
    }}
