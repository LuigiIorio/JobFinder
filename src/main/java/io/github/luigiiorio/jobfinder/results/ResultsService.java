package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.FilterSettingsRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Chooses which postings to show with the filters of the user, and prepares the pages. */
@Service
class ResultsService {

    /** A sync takes a few minutes: until then its companies are not late. */
    private static final Duration TIME_TO_SYNC = Duration.ofHours(1);

    private final AnalysisRepository analysisRepository;
    private final FilterSettingsRepository filterRepository;
    private final SyncSchedule syncSchedule;
    private final ZoneId zone;

    ResultsService(AnalysisRepository analysisRepository, FilterSettingsRepository filterRepository,
                   SyncSchedule syncSchedule, @Value("${jobfinder.sync.zone}") String zone) {
        this.analysisRepository = analysisRepository;
        this.filterRepository = filterRepository;
        this.syncSchedule = syncSchedule;
        this.zone = ZoneId.of(zone);
    }

    /** @param days only the jobs that are new in the last days, null for all */
    ResultsPage page(Instant now, Integer days) {
        Map<Verdict, List<AnalyzedPosting>> postings = analysisRepository.findOpenPostings().stream()
                .collect(Collectors.groupingBy(posting -> Verdict.of(posting.analysis(), posting.status())));
        List<AnalyzedPosting> jobs = postings.getOrDefault(Verdict.PASS, List.of()).stream()
                .filter(posting -> days == null || !posting.newSince().isBefore(now.minus(Duration.ofDays(days))))
                .sorted(Comparator.comparing(AnalyzedPosting::newSince).reversed())
                .toList();

        FilterSettings filters = filterRepository.current();
        List<JobCard> cards = new ArrayList<>();
        List<List<FilterResult>> rejected = new ArrayList<>();
        for (AnalyzedPosting job : jobs) {
            List<FilterResult> results = filters.check(job.analysis());
            if (results.stream().allMatch(FilterResult::passes)) {
                cards.add(JobCard.of(job, freshness(job, now), zone));
            } else {
                rejected.add(results);
            }
        }

        long needsReview = postings.getOrDefault(Verdict.NEEDS_REVIEW, List.of()).size()
                + analysisRepository.countNeverAnalyzed(AnalysisStatus.FAILED);
        return new ResultsPage(days, filters, FilterRow.inUse(filters), cards, jobs.size(), HiddenJobs.of(rejected),
                analysisRepository.countNeverAnalyzed(AnalysisStatus.WAITING), needsReview);
    }

    /** Empty if the posting does not exist or was never analyzed. */
    Optional<PostingPage> posting(Long id, Instant now) {
        return analysisRepository.findToShow(id).map(analysis -> postingPage(analysis, now));
    }

    private PostingPage postingPage(Analysis analysis, Instant now) {
        AnalyzedPosting posting = AnalyzedPosting.of(analysis);
        return new PostingPage(JobCard.of(posting, freshness(posting, now), zone), !analysis.getJobPosting().isOpen(),
                FilterRow.of(analysis, filterRepository.current()), analysis.getTechStack(),
                PostingPage.safe(analysis.getJobPosting().getDescription()));
    }

    private Freshness freshness(AnalyzedPosting posting, Instant now) {
        Instant syncedAt = posting.companySyncedAt();
        boolean late = posting.companyFailingSince() != null || syncedAt == null
                || syncedAt.isBefore(syncSchedule.lastSyncTime(now.minus(TIME_TO_SYNC)));
        return Freshness.of(posting.lastSeenAt(), late, now, zone);
    }
}
