package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Chooses which postings to show, and prepares their cards. */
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

    /** @param days only the jobs that are new in the last days, null for all */
    ResultsPage page(Instant now, Integer days) {
        Map<Verdict, List<AnalyzedPosting>> postings = analysisRepository.findOpenPostings().stream()
                .collect(Collectors.groupingBy(posting -> Verdict.of(posting.analysis(), posting.status())));
        List<JobCard> cards = postings.getOrDefault(Verdict.PASS, List.of()).stream()
                .filter(posting -> days == null || !posting.newSince().isBefore(now.minus(Duration.ofDays(days))))
                .sorted(Comparator.comparing(AnalyzedPosting::newSince).reversed())
                .map(posting -> JobCard.of(posting, freshness(posting, now), zone))
                .toList();
        long needsReview = postings.getOrDefault(Verdict.NEEDS_REVIEW, List.of()).size()
                + analysisRepository.countNeverAnalyzed(AnalysisStatus.FAILED);
        return new ResultsPage(days, cards, analysisRepository.countNeverAnalyzed(AnalysisStatus.WAITING), needsReview);
    }

    private Freshness freshness(AnalyzedPosting posting, Instant now) {
        Instant syncedAt = posting.companySyncedAt();
        boolean late = posting.companyFailingSince() != null || syncedAt == null
                || syncedAt.isBefore(syncSchedule.lastSyncTime(now.minus(TIME_TO_SYNC)));
        return Freshness.of(posting.lastSeenAt(), late, now, zone);
    }
}
