package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Downloads the postings of every company and brings the database up to date. */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    /** After this many failures a company waits for the next scheduled sync. */
    static final int MAX_ATTEMPTS = 3;
    /** After this many days without its job board a company is switched off: it closed the page, or it changed system. */
    static final int SWITCH_OFF_AFTER_DAYS = 7;
    /** After this many days of failures that are our fault, or of a whole job board, somebody has to look. */
    static final int ALERT_AFTER_DAYS = 3;
    /** More failures than one company out of this many are not a problem of the companies: the job board is down or has changed. */
    private static final int ONE_OUT_OF = 10;

    private final CompanyRepository companyRepository;
    private final JobPostingRepository jobPostingRepository;
    private final SyncSchedule schedule;
    private final List<JobBoard> jobBoards;
    private final TransactionTemplate transactionTemplate;
    private final PostingLock postingLock;
    private final Set<AtsType> turnedOff;

    /** @param turnedOff the job boards to leave alone, for example because they asked it: their ads are closed at the next start */
    public SyncService(CompanyRepository companyRepository, JobPostingRepository jobPostingRepository,
                       SyncSchedule schedule, List<JobBoard> jobBoards,
                       TransactionTemplate transactionTemplate, PostingLock postingLock,
                       @Value("${jobfinder.sync.without:}") Set<AtsType> turnedOff) {
        this.companyRepository = companyRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.schedule = schedule;
        this.jobBoards = jobBoards;
        this.transactionTemplate = transactionTemplate;
        this.postingLock = postingLock;
        this.turnedOff = turnedOff;
    }

    /** Syncs every company of these job boards, even the ones already up to date. */
    public List<CompanySyncResult> syncAll(Predicate<JobBoard> onThese) {
        return sync(onThese, company -> !company.isSwitchedOff());
    }

    /** Syncs only the companies that are behind: not synced since the last scheduled sync time, with attempts left. */
    public List<CompanySyncResult> syncDue(Predicate<JobBoard> onThese) {
        return sync(onThese, company -> company.needsSync(schedule.lastSyncTime(Instant.now()), MAX_ATTEMPTS));
    }

    /** One sync at a time: if another one is running, this one waits. */
    private List<CompanySyncResult> sync(Predicate<JobBoard> onThese, Predicate<Company> toSync) {
        List<CompanySyncResult> results = postingLock.run(() -> {
            closeTurnedOff();
            return syncCompanies(companyRepository.findAll().stream()
                    .filter(company -> !turnedOff.contains(company.getAtsType()) && onThese.test(jobBoard(company.getAtsType())))
                    .filter(toSync).toList());
        });
        logTotal(results);
        return results;
    }

    /** Its companies stay as they are: without the setting, the next sync downloads them and opens their ads again. */
    private void closeTurnedOff() {
        if (turnedOff.isEmpty()) {
            return;
        }
        Integer closed = transactionTemplate.execute(status -> {
            List<JobPosting> open = jobPostingRepository.findOpenOn(turnedOff);
            Instant now = Instant.now();
            open.forEach(posting -> posting.close(now));
            return open.size();
        });
        log.info("Not synced, by our choice: {}. {} postings closed", turnedOff, closed);
    }

    /**
     * The job boards all together, a few companies at a time each (BoardDownload). The companies of a job board that is down did
     * not fail: they are still behind, and the next start (within an hour) tries them.
     */
    private List<CompanySyncResult> syncCompanies(List<Company> companies) {
        List<CompanySyncResult> results = Collections.synchronizedList(new ArrayList<>());
        List<Company> notDownloaded = Collections.synchronizedList(new ArrayList<>());
        Map<JobBoard, List<Company>> byJobBoard = companies.stream().collect(Collectors.groupingBy(company -> jobBoard(company.getAtsType())));
        Map<AtsType, Integer> down = new BoardDownload<>(Company::getBoardSlug, new BoardDownload.Receiver<Company>() {

            @Override
            public Predicate<String> textNeeded(Company company) {
                return textNeededFor(company);
            }

            @Override
            public void downloaded(Company company, List<FetchedPosting> postings) {
                results.add(saveCompany(company, postings));
            }

            @Override
            public void failed(Company company, RuntimeException error) {
                recordFailure(company, error);
                notDownloaded.add(company);
                results.add(CompanySyncResult.failed(company.getBoardSlug(), error.getMessage()));
            }
        }).run(byJobBoard);
        down.forEach((type, count) -> log.warn("{} does not answer: {} of its companies wait for the next start", type, count));
        Map<AtsType, List<Company>> failed = new EnumMap<>(AtsType.class);
        down.keySet().forEach(type -> failed.put(type, List.of()));
        failed.putAll(notDownloaded.stream().collect(Collectors.groupingBy(Company::getAtsType)));
        failed.forEach((type, itsFailed) -> lookAtFailures(type, itsFailed, down.containsKey(type)));
        return results;
    }

    /**
     * One company that is not there any more is not a reason to call somebody: after some days it is switched off. But if many
     * companies of a job board fail together the problem is the job board, and none of them is switched off.
     */
    private void lookAtFailures(AtsType type, List<Company> failed, boolean down) {
        Instant now = Instant.now();
        List<Company> all = companyRepository.findByAtsTypeAndSwitchedOffAtIsNull(type);
        boolean jobBoardProblem = down || failed.size() >= BoardDownload.DOWN_AFTER && failed.size() * ONE_OUT_OF > all.size();
        if (!jobBoardProblem) {
            failed.stream().filter(company -> reload(company).daysFailing(now) >= SWITCH_OFF_AFTER_DAYS).forEach(this::switchOff);
            return;
        }
        long companiesInTrouble = all.stream().filter(company -> company.isBehindBy(Duration.ofDays(1), now)).count();
        // Only at the first start after each scheduled sync: the others, every hour, find the same problem
        boolean firstStart = now.isBefore(schedule.lastSyncTime(now).plus(Duration.ofHours(1)));
        if (companiesInTrouble >= BoardDownload.DOWN_AFTER && firstStart) {
            log.error("{}: {} COMPANIES WITHOUT A SYNC FOR MORE THAN A DAY. Check if it blocked us, or changed its answers", type,
                    companiesInTrouble);
        }
    }

    /** Its postings are closed: nobody can say that they are still open. Its place in the list stays, with the date (site: /companies/failing). */
    private void switchOff(Company company) {
        Integer closed = transactionTemplate.execute(status -> {
            Company current = reload(company);
            Instant now = Instant.now();
            current.switchOff(now);
            List<JobPosting> open = jobPostingRepository.findByCompany(current).stream().filter(JobPosting::isOpen).toList();
            open.forEach(posting -> posting.close(now));
            return open.size();
        });
        log.warn("Sync {}: switched off after {} days without its job board, {} postings closed", company.getBoardSlug(),
                SWITCH_OFF_AFTER_DAYS, closed);
    }

    private JobBoard jobBoard(AtsType type) {
        return jobBoards.stream().filter(jobBoard -> jobBoard.type() == type).findFirst().orElseThrow();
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

    /** The titles that save() does not leave out: without this the text of thousands of other jobs would fill the memory. */
    private Predicate<String> textNeededFor(Company company) {
        Set<String> saved = jobPostingRepository.findOpenTitles(company);
        return title -> isBlank(title) || DeveloperTitleFilter.matches(title) || saved.contains(title);
    }

    private CompanySyncResult saveCompany(Company company, List<FetchedPosting> fetched) {
        String slug = company.getBoardSlug();
        CompanySyncResult result;
        try {
            // One transaction per company: if saving fails halfway, this company's changes are undone
            result = transactionTemplate.execute(status -> {
                Company current = reload(company);
                CompanySyncResult saved = save(current, fetched);
                current.syncSucceeded(Instant.now(), fetched.size());
                return saved;
            });
        } catch (RuntimeException e) {
            Company failed = recordFailure(company, e);
            if (failed.daysFailing(Instant.now()) >= ALERT_AFTER_DAYS) {
                log.error("Sync {}: ITS POSTINGS CANNOT BE SAVED FOR {} DAYS", slug, failed.daysFailing(Instant.now()));
            }
            return CompanySyncResult.failed(slug, e.getMessage());
        }
        log.info("Sync {}: downloaded {}, saved {}, updated {}, closed {}, skipped {}, filtered {}, outside {}",
                slug, result.downloaded(), result.saved(), result.updated(), result.closed(), result.skipped(),
                result.filtered(), result.outside());
        return result;
    }

    /** Nothing is saved or closed for this company, and the sync goes on with the next one. */
    private Company recordFailure(Company company, RuntimeException error) {
        String slug = company.getBoardSlug();
        Instant now = Instant.now();
        Company failed = transactionTemplate.execute(status -> {
            Company current = reload(company);
            current.syncFailed(now, schedule.lastSyncTime(now));
            return current;
        });
        log.warn("Sync {}: failed, nothing changed (failure {} since the last scheduled sync, automatic retries stop at {})",
                slug, failed.getFailedAttempts(), MAX_ATTEMPTS, error);
        return failed;
    }

    private Company reload(Company company) {
        return companyRepository.findById(company.getId()).orElseThrow();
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
            // Not marked as on the board: a saved posting that stops being a developer role gets closed. But if its title is still
            // the same it was the filter that changed: it stays, because Claude can have read it already
            if (!isBlank(posting.title()) && (NotOneJob.matches(posting.title())
                    || !DeveloperTitleFilter.matches(posting.title()) && !isSavedWithThisTitle(posting, stored))) {
                log.debug("Sync {}: filtered out, not a developer role, or not one job: {}", slug, posting.title());
                filtered++;
                continue;
            }
            // Same here: a saved posting that moves to a place where a visa is needed gets closed
            if (!isBlank(posting.location()) && !LocationFilter.matches(posting.location(), posting.country())) {
                log.debug("Sync {}: filtered out, visa needed: {} [{}]{}", slug, posting.title(), posting.location(),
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

    private static boolean isSavedWithThisTitle(FetchedPosting posting, Map<String, JobPosting> stored) {
        JobPosting saved = stored.get(posting.externalId());
        return saved != null && saved.isOpen() && saved.getTitle().equals(posting.title());
    }

    /** Returns why the posting cannot be saved, or null if it is valid. */
    private static String findProblem(FetchedPosting posting) {
        if (isBlank(posting.externalId())) return "missing external_id";
        if (isBlank(posting.title())) return "missing title";
        if (isBlank(posting.location())) return "missing location";
        if (isBlank(posting.description())) return "missing description";
        if (isBlank(posting.url())) return "missing url";
        // It becomes the link of "Apply": an address like javascript:... would run code in the browser of the visitor
        if (!posting.url().strip().toLowerCase(Locale.ROOT).matches("https?://.+")) return "url is not a web address";
        if (posting.publishedAt() == null) return "missing published date";
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
