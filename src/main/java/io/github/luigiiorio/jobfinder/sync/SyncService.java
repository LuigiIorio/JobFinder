package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Downloads the postings of every company and brings the database up to date. */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    /** After this many failures a company waits for the next scheduled sync. */
    static final int MAX_ATTEMPTS = 3;
    /** After this many days of failures somebody has to look at the company. */
    static final int ALERT_AFTER_DAYS = 3;

    private final CompanyRepository companyRepository;
    private final JobPostingRepository jobPostingRepository;
    private final SyncSchedule schedule;
    private final GreenhouseClient greenhouseClient;
    private final LeverClient leverClient;
    private final TransactionTemplate transactionTemplate;
    private final PostingLock postingLock;
    private final ApplicationEventPublisher events;

    public SyncService(CompanyRepository companyRepository, JobPostingRepository jobPostingRepository,
                       SyncSchedule schedule, GreenhouseClient greenhouseClient,
                       LeverClient leverClient, TransactionTemplate transactionTemplate,
                       PostingLock postingLock, ApplicationEventPublisher events) {
        this.companyRepository = companyRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.schedule = schedule;
        this.greenhouseClient = greenhouseClient;
        this.leverClient = leverClient;
        this.transactionTemplate = transactionTemplate;
        this.postingLock = postingLock;
        this.events = events;
    }

    /** Syncs every company, even the ones already up to date. */
    public List<CompanySyncResult> syncAll() {
        return sync(company -> true);
    }

    /** Syncs only the companies that are behind: not synced since the last scheduled sync time, with attempts left. */
    public List<CompanySyncResult> syncDue() {
        return sync(company -> company.needsSync(schedule.lastSyncTime(Instant.now()), MAX_ATTEMPTS));
    }

    /** One sync at a time, and never together with an analysis: if one is running, this one waits. */
    private List<CompanySyncResult> sync(Predicate<Company> toSync) {
        List<CompanySyncResult> results = postingLock.run(() ->
                companyRepository.findAll().stream().filter(toSync).map(this::syncCompany).toList());
        logTotal(results);
        events.publishEvent(new SyncFinished());
        return results;
    }

    /** The key numbers of the app: everything the job boards sent, before any posting is left out. */
    private static void logTotal(List<CompanySyncResult> results) {
        if (results.isEmpty()) {
            return;
        }
        List<CompanySyncResult> synced = results.stream().filter(result -> result.error() == null).toList();
        int downloaded = synced.stream().mapToInt(CompanySyncResult::downloaded).sum();
        log.info("Sync finished: {} postings downloaded from {} companies before any filter, failed companies: {}",
                downloaded, synced.size(), results.size() - synced.size());
    }

    private CompanySyncResult syncCompany(Company company) {
        String slug = company.getBoardSlug();
        CompanySyncResult result;
        try {
            List<FetchedPosting> fetched = fetch(company);
            // One transaction per company: if saving fails halfway, this company's changes are undone
            result = transactionTemplate.execute(status -> {
                Company current = reload(company);
                CompanySyncResult saved = save(current, fetched);
                current.syncSucceeded(Instant.now(), fetched.size());
                return saved;
            });
        } catch (RuntimeException e) {
            // Nothing is saved or closed for this company, and the sync goes on with the next one
            recordFailure(company, e);
            return CompanySyncResult.failed(slug, e.getMessage());
        }
        log.info("Sync {}: downloaded {}, saved {}, updated {}, closed {}, skipped {}, filtered {}, outside {}",
                slug, result.downloaded(), result.saved(), result.updated(), result.closed(), result.skipped(),
                result.filtered(), result.outside());
        return result;
    }

    private void recordFailure(Company company, RuntimeException error) {
        String slug = company.getBoardSlug();
        Instant now = Instant.now();
        Company failed = transactionTemplate.execute(status -> {
            Company current = reload(company);
            current.syncFailed(now, schedule.lastSyncTime(now));
            return current;
        });
        log.warn("Sync {}: failed, nothing changed (failure {} since the last scheduled sync, automatic retries stop at {})",
                slug, failed.getFailedAttempts(), MAX_ATTEMPTS, error);
        if (failed.daysFailing(now) >= ALERT_AFTER_DAYS) {
            log.error("Sync {}: FAILING FOR {} DAYS, check its job board by hand", slug, failed.daysFailing(now));
        }
    }

    private Company reload(Company company) {
        return companyRepository.findById(company.getId()).orElseThrow();
    }

    private List<FetchedPosting> fetch(Company company) {
        return switch (company.getAtsType()) {
            case GREENHOUSE -> greenhouseClient.fetchPostings(company.getBoardSlug());
            case LEVER -> leverClient.fetchPostings(company.getBoardSlug());
        };
    }

    private CompanySyncResult save(Company company, List<FetchedPosting> fetched) {
        String slug = company.getBoardSlug();
        Instant now = Instant.now();
        Map<String, JobPosting> stored = jobPostingRepository.findByCompany(company).stream()
                .collect(Collectors.toMap(JobPosting::getExternalId, Function.identity()));
        Set<String> onBoard = new HashSet<>();
        int saved = 0;
        int updated = 0;
        int skipped = 0;
        int filtered = 0;
        int outside = 0;

        for (FetchedPosting posting : fetched) {
            // Not marked as on the board: a saved posting that stops being a developer role gets closed
            if (!isBlank(posting.title()) && !DeveloperTitleFilter.matches(posting.title())) {
                log.info("Sync {}: filtered out, not a developer role: {}", slug, posting.title());
                filtered++;
                continue;
            }
            // Same here: a saved posting that moves to a place where a visa is needed gets closed
            if (!isBlank(posting.location()) && !LocationFilter.matches(posting.location(), posting.country())) {
                log.info("Sync {}: filtered out, visa needed: {} [{}]{}", slug, posting.title(), posting.location(),
                        posting.country() == null ? "" : " country " + posting.country());
                outside++;
                continue;
            }

            String problem = findProblem(posting);
            // Mark it as still on the board even if invalid, so an old saved copy is not closed
            boolean firstTime = posting.externalId() == null || onBoard.add(posting.externalId());
            if (problem == null && !firstTime) {
                problem = "duplicate external_id";
            }
            if (problem != null) {
                log.warn("Sync {}: skipped posting {}: {}", slug, posting.externalId(), problem);
                skipped++;
                continue;
            }

            JobPosting existing = stored.get(posting.externalId());
            if (existing == null) {
                jobPostingRepository.save(new JobPosting(company, posting.externalId(), posting.content(), now));
                saved++;
            } else if (existing.refresh(posting.content(), now)) {
                updated++;
            }
        }

        int closed = 0;
        for (JobPosting posting : stored.values()) {
            if (posting.isOpen() && !onBoard.contains(posting.getExternalId())) {
                posting.close(now);
                closed++;
            }
        }
        return new CompanySyncResult(slug, fetched.size(), saved, updated, closed, skipped, filtered, outside, null);
    }

    /** Returns why the posting cannot be saved, or null if it is valid. */
    private static String findProblem(FetchedPosting posting) {
        if (isBlank(posting.externalId())) return "missing external_id";
        if (isBlank(posting.title())) return "missing title";
        if (isBlank(posting.location())) return "missing location";
        if (isBlank(posting.description())) return "missing description";
        if (isBlank(posting.url())) return "missing url";
        if (posting.publishedAt() == null) return "missing published date";
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
