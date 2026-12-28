package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.SafeHtml;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Chooses which postings to show with the filters of the visitor, and prepares the pages. */
@Service
class ResultsService {

    /** A sync takes a few minutes: until then its companies are not late. */
    private static final Duration TIME_TO_SYNC = Duration.ofHours(1);

    private final AnalysisRepository analysisRepository;
    private final SyncSchedule syncSchedule;
    private final ZoneId zone;

    ResultsService(AnalysisRepository analysisRepository, SyncSchedule syncSchedule,
                   @Value("${jobfinder.sync.zone}") String zone) {
        this.analysisRepository = analysisRepository;
        this.syncSchedule = syncSchedule;
        this.zone = ZoneId.of(zone);
    }

    /**
     * @param days       only the jobs that are new in the last days, null for all
     * @param marks      the marked jobs are left out: they are on their own page
     * @param justMarked the job marked with the last click, null if none
     */
    ResultsPage page(Instant now, Integer days, FilterSettings filters, Marks marks, Long justMarked) {
        MarkedJob lastClick = justMarked == null ? null : marks.of(justMarked);
        Map<Verdict, List<AnalyzedPosting>> postings = analysisRepository.findOpenPostings().stream()
                .filter(posting -> marks.of(posting.id()) == null || isOf(lastClick, posting))
                .collect(Collectors.groupingBy(posting -> Verdict.of(posting.analysis(), posting.status())));
        List<AnalyzedPosting> jobs = postings.getOrDefault(Verdict.PASS, List.of()).stream()
                .filter(posting -> days == null || !posting.newSince().isBefore(now.minus(Duration.ofDays(days))))
                .sorted(Comparator.comparing(AnalyzedPosting::newSince).reversed())
                .toList();

        List<JobCard> cards = new ArrayList<>();
        List<List<FilterResult>> rejected = new ArrayList<>();
        Map<Long, MarkedJob> similar = new HashMap<>();
        boolean lastClickShown = false;
        for (AnalyzedPosting job : jobs) {
            if (isOf(lastClick, job)) {
                // Whatever the filters are: after the first login they can be other ones, and the visitor looks for this job
                lastClickShown = true;
                cards.add(JobCard.of(job, freshness(job, now), zone));
                continue;
            }
            List<FilterResult> results = filters.check(job.analysis(), job.workMode());
            if (results.stream().allMatch(FilterResult::passes)) {
                cards.add(JobCard.of(job, freshness(job, now), zone));
                similar.put(job.id(), marks.similarApplication(nameOf(job)));
            } else {
                rejected.add(results);
            }
        }

        long needsReview = postings.getOrDefault(Verdict.NEEDS_REVIEW, List.of()).stream()
                .filter(posting -> !isOf(lastClick, posting)).count() + analysisRepository.countNeverAnalyzed(AnalysisStatus.FAILED);
        return new ResultsPage(days, filters, FilterRow.inUse(filters), cards, jobs.size() - (lastClickShown ? 1 : 0),
                HiddenJobs.of(rejected), analysisRepository.countNeverAnalyzed(AnalysisStatus.WAITING), needsReview,
                similar, lastClickShown ? lastClick : null);
    }

    private static boolean isOf(MarkedJob marked, AnalyzedPosting posting) {
        return marked != null && marked.id().equals(posting.id());
    }

    private static PostingName nameOf(AnalyzedPosting posting) {
        return new PostingName(posting.id(), posting.title(), posting.company(), posting.url(), null);
    }

    /** Empty if the posting does not exist or was never analyzed. */
    Optional<PostingPage> posting(Long id, Instant now, FilterSettings filters, Marks marks) {
        return analysisRepository.findToShow(id).map(analysis -> postingPage(analysis, now, filters, marks));
    }

    private PostingPage postingPage(Analysis analysis, Instant now, FilterSettings filters, Marks marks) {
        AnalyzedPosting posting = AnalyzedPosting.of(analysis);
        return new PostingPage(JobCard.of(posting, freshness(posting, now), zone), !analysis.getJobPosting().isOpen(),
                FilterRow.of(posting, filters), analysis.getTechStack(), posting.workModeOnlyOnTheBoard(),
                SafeHtml.of(analysis.getJobPosting().getDescription()), marks.of(posting.id()), marks.similarApplication(nameOf(posting)));
    }

    private Freshness freshness(AnalyzedPosting posting, Instant now) {
        Instant syncedAt = posting.companySyncedAt();
        boolean late = posting.companyFailingSince() != null || syncedAt == null
                || syncedAt.isBefore(syncSchedule.lastSyncTime(now.minus(TIME_TO_SYNC)));
        return Freshness.of(posting.lastSeenAt(), late, now, zone);
    }
}
