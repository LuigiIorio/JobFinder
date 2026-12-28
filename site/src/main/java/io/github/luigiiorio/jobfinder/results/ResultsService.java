package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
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
        List<SameLevel> jobs = jobs().stream()
                .map(ads -> new SameLevel(SameJob.level(ads), SameJob.withoutCopies(ads, marks).stream()
                        .filter(ad -> marks.of(ad.id()) == null || isOf(lastClick, ad))
                        .filter(ad -> days == null || !ad.newSince().isBefore(now.minus(Duration.ofDays(days))))
                        .toList()))
                .filter(job -> !job.ads().isEmpty())
                .sorted(Comparator.comparing((SameLevel job) -> job.ads().getFirst().newSince()).reversed())
                .toList();

        List<JobGroup> cards = new ArrayList<>();
        List<List<FilterResult>> rejected = new ArrayList<>();
        boolean lastClickShown = false;
        long shown = 0;
        for (SameLevel job : jobs) {
            List<JobCard> ads = new ArrayList<>();
            List<List<FilterResult>> rejectedAds = new ArrayList<>();
            AnalyzedPosting passed = null;
            for (AnalyzedPosting ad : job.ads()) {
                if (isOf(lastClick, ad)) {
                    // Whatever the filters are: after the first login they can be other ones, and the visitor looks for this job
                    lastClickShown = true;
                    ads.add(JobCard.of(ad, job.level(), freshness(ad, now), zone));
                    continue;
                }
                List<FilterResult> results = filters.check(ad.analysis(), ad.workMode(), job.level());
                if (results.stream().allMatch(FilterResult::passes)) {
                    passed = ad;
                    ads.add(JobCard.of(ad, job.level(), freshness(ad, now), zone));
                } else {
                    rejectedAds.add(results);
                }
            }
            if (!ads.isEmpty()) {
                cards.add(JobGroup.of(ads, passed == null ? null : marks.similarApplication(nameOf(passed))));
            }
            if (passed != null) {
                shown++;
            } else if (!rejectedAds.isEmpty()) {
                rejected.add(HiddenJobs.closest(rejectedAds));
            }
        }

        return new ResultsPage(days, filters, FilterRow.inUse(filters), cards, shown, shown + rejected.size(),
                HiddenJobs.of(rejected), lastClickShown ? lastClick : null);
    }

    /** @param ads the ones to show, the newest first. The level also counts the others, so it does not change after a mark */
    private record SameLevel(Seniority level, List<AnalyzedPosting> ads) {
    }

    /** All the open jobs, each one with all its ads, the newest first. */
    private List<List<AnalyzedPosting>> jobs() {
        return SameJob.group(analysisRepository.findOpenPostings().stream()
                .filter(posting -> Verdict.of(posting.analysis(), posting.status()) == Verdict.PASS)
                .sorted(Comparator.comparing(AnalyzedPosting::newSince).reversed())
                .toList());
    }

    private static boolean isOf(MarkedJob marked, AnalyzedPosting posting) {
        return marked != null && marked.id().equals(posting.id());
    }

    static PostingName nameOf(AnalyzedPosting posting) {
        return new PostingName(posting.id(), posting.title(), posting.company(), posting.url(), null);
    }

    /** Empty if the posting does not exist or was never analyzed. */
    Optional<PostingPage> posting(Long id, Instant now, FilterSettings filters, Marks marks) {
        return analysisRepository.findToShow(id).map(analysis -> postingPage(analysis, now, filters, marks));
    }

    private PostingPage postingPage(Analysis analysis, Instant now, FilterSettings filters, Marks marks) {
        AnalyzedPosting posting = AnalyzedPosting.of(analysis);
        // The same level as on its card. A closed ad is not in the list any more, and keeps its own
        Seniority level = jobs().stream().filter(ads -> ads.stream().anyMatch(ad -> ad.id().equals(posting.id()))).findFirst()
                .map(SameJob::level).orElse(analysis.getSeniority());
        return new PostingPage(JobCard.of(posting, level, freshness(posting, now), zone), !analysis.getJobPosting().isOpen(),
                FilterRow.of(posting, level, filters), analysis.getTechStack(), posting.workModeOnlyOnTheBoard(),
                SafeHtml.of(analysis.getJobPosting().getDescription()), marks.of(posting.id()), marks.similarApplication(nameOf(posting)));
    }

    private Freshness freshness(AnalyzedPosting posting, Instant now) {
        Instant syncedAt = posting.companySyncedAt();
        boolean late = posting.companyFailingSince() != null || syncedAt == null
                || syncedAt.isBefore(syncSchedule.lastSyncTime(now.minus(TIME_TO_SYNC)));
        return Freshness.of(posting.lastSeenAt(), late, now, zone);
    }
}
