package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Downloads the postings of every company and brings the database up to date. */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    private final CompanyRepository companyRepository;
    private final JobPostingRepository jobPostingRepository;
    private final GreenhouseClient greenhouseClient;
    private final TransactionTemplate transactionTemplate;

    public SyncService(CompanyRepository companyRepository, JobPostingRepository jobPostingRepository,
                       GreenhouseClient greenhouseClient, TransactionTemplate transactionTemplate) {
        this.companyRepository = companyRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.greenhouseClient = greenhouseClient;
        this.transactionTemplate = transactionTemplate;
    }

    public List<CompanySyncResult> syncAll() {
        return companyRepository.findAll().stream().map(this::syncCompany).toList();
    }

    private CompanySyncResult syncCompany(Company company) {
        String slug = company.getBoardSlug();
        List<FetchedPosting> fetched;
        try {
            fetched = fetch(company);
        } catch (RuntimeException e) {
            // Failed fetch: we don't know which postings are still open, so nothing is closed
            log.warn("Sync {}: fetch failed, nothing changed: {}", slug, e.getMessage());
            return CompanySyncResult.failed(slug, e.getMessage());
        }

        // One transaction per company: if saving fails halfway, this company's changes are undone
        CompanySyncResult result = transactionTemplate.execute(status -> save(company, fetched));
        log.info("Sync {}: saved {}, updated {}, closed {}, skipped {}, filtered {}",
                slug, result.saved(), result.updated(), result.closed(), result.skipped(),
                result.filtered());
        return result;
    }

    private List<FetchedPosting> fetch(Company company) {
        return switch (company.getAtsType()) {
            case GREENHOUSE -> greenhouseClient.fetchPostings(company.getBoardSlug());
            case LEVER -> throw new IllegalStateException("Lever is not supported yet");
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

        for (FetchedPosting posting : fetched) {
            // Not marked as on the board: a saved posting that stops being a developer role gets closed
            if (!isBlank(posting.title()) && !DeveloperTitleFilter.matches(posting.title())) {
                log.info("Sync {}: filtered out, not a developer role: {}", slug, posting.title());
                filtered++;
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
        return new CompanySyncResult(slug, saved, updated, closed, skipped, filtered, null);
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
