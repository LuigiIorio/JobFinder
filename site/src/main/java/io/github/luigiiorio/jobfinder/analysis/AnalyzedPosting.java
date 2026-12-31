package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * A posting with its facts, without the text of the ad and the sentences of the facts, which are long.
 *
 * @param companyId     a company that uses two job boards has two numbers and one name
 * @param boardWorkMode what the company chose in the form of its job board, null if there is nothing
 * @param boardLocation the place in the words of the job board
 * @param moving        what the ad says to who would move there, null if it says nothing
 * @param places        the cities of the ad that a visitor can look for
 */
public record AnalyzedPosting(Long id, Analysis analysis, AnalysisStatus status, String title, String url, Instant publishedAt,
                              Instant lastSeenAt, Long companyId, String company, Instant companySyncedAt, Instant companyFailingSince, WorkMode boardWorkMode, String boardLocation, Moving moving,
                              AdCities places) {

    public AnalyzedPosting(Long id, Analysis analysis, AnalysisStatus status, String title, String url, Instant publishedAt, Instant lastSeenAt,
                           Long companyId, String company, Instant companySyncedAt, Instant companyFailingSince, WorkMode boardWorkMode,
                           String boardLocation, Moving moving) {
        this(id, analysis, status, title, url, publishedAt, lastSeenAt, companyId, company, companySyncedAt, companyFailingSince, boardWorkMode,
                boardLocation, moving, AdCities.of(analysis.getCities(), analysis.getCountries(), boardLocation));
    }

    /** For the list, that reads only one of the sentences of the facts. */
    public AnalyzedPosting(Long id, Analysis analysis, AnalysisStatus status, String title, String url, Instant publishedAt, Instant lastSeenAt,
                           Long companyId, String company, Instant companySyncedAt, Instant companyFailingSince, WorkMode boardWorkMode,
                           String boardLocation, Origin residence) {
        this(id, analysis, status, title, url, publishedAt, lastSeenAt, companyId, company, companySyncedAt, companyFailingSince, boardWorkMode,
                boardLocation, Moving.of(analysis.getResidenceRequired(), residence));
    }

    public static AnalyzedPosting of(Analysis analysis) {
        JobPosting posting = analysis.getJobPosting();
        Company company = posting.getCompany();
        return new AnalyzedPosting(posting.getId(), analysis, posting.getAnalysisStatus(), posting.getTitle(), posting.getUrl(),
                posting.getPublishedAt(), posting.getLastSeenAt(), company.getId(), company.getName(),
                company.getLastSyncedAt(), company.getFailingSince(),
                posting.getBoardWorkMode(), posting.getLocation(), analysis.facts().origins().get(Fact.RESIDENCE));
    }

    /** The text of the ad wins. The field of the job board counts only when the text does not say it. Null also when the ad is not clear. */
    public WorkMode workMode() {
        return analysis.getWorkMode() != null ? analysis.getWorkMode() : isWorkModeClear() ? boardWorkMode : null;
    }

    /** All the ones that can be right: more than one if the ad contradicts itself. Empty if the ad does not say it. */
    public List<WorkMode> possibleWorkModes() {
        if (!isWorkModeClear()) {
            return analysis.sidesOf(Fact.WORK_MODE).stream().flatMap(side -> side.says().stream()).map(WorkMode::valueOf).distinct().toList();
        }
        return workMode() == null ? List.of() : List.of(workMode());
    }

    public boolean workModeOnlyOnTheBoard() {
        return analysis.getWorkMode() == null && isWorkModeClear() && boardWorkMode != null;
    }

    private boolean isWorkModeClear() {
        return analysis.sidesOf(Fact.WORK_MODE).isEmpty();
    }
}
