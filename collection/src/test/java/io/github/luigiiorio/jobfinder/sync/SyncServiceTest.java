package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClientException;

/** Runs the sync on a real PostgreSQL, with fake job board answers. Companies come from the migrations. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@Import(TestcontainersConfiguration.class)
class SyncServiceTest {

    private static final Instant PUBLISHED = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    SyncService syncService;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    GreenhouseClient greenhouseClient; // boards we don't set up return an empty list

    @MockitoBean
    LeverClient leverClient; // same here

    @BeforeEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
        jdbcTemplate.update("UPDATE company SET last_synced_at = NULL, failing_since = NULL, last_failed_at = NULL, failed_attempts = 0");
    }

    @Test
    void savesNewPostingsAndSkipsInvalidOnes() {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Go Developer", null));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 2, 1, 0, 0, 1, 0, 0, null));
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("1");
    }

    @Test
    void sameDataAgainOnlyMovesLastSeen() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        Instant firstSeen = stored("1").getLastSeenAt();

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 1, 0, 0, 0, 0, 0, 0, null));
        assertThat(stored("1").getLastSeenAt()).isAfter(firstSeen);
        assertThat(stored("1").getChanges()).isEqualTo(1); // nothing new to tell
    }

    @Test
    void changedContentCountsAsUpdated() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        String oldHash = stored("1").getContentHash();

        boardReturns(posting("1", "Java Developer", "Paris"));
        CompanySyncResult result = syncN26();

        assertThat(result.updated()).isEqualTo(1);
        assertThat(stored("1").getLocation()).isEqualTo("Paris");
        assertThat(stored("1").getContentHash()).isNotEqualTo(oldHash);
    }

    @Test
    void missingPostingIsClosedAndReopenedWhenItComesBack() {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Kotlin Developer", "Berlin"));
        syncN26();

        boardReturns(posting("1", "Java Developer", "Berlin"));
        assertThat(syncN26().closed()).isEqualTo(1);
        assertThat(stored("2").getClosedAt()).isNotNull();

        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Kotlin Developer", "Berlin"));
        assertThat(syncN26().updated()).isEqualTo(1);
        assertThat(stored("2").getClosedAt()).isNull();
    }

    /** It is not part of the text: the version stays the same, so Claude does not read the ad again. But the site has to know. */
    @Test
    void theWorkModeOfTheBoardIsSavedWithoutANewVersionOfTheText() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        JobPosting before = stored("1");

        boardReturns(new FetchedPosting("1", "Java Developer", "Berlin", null, "<p>We build things.</p>", "https://example.com/1",
                PUBLISHED, WorkMode.HYBRID));
        CompanySyncResult result = syncN26();

        assertThat(result.updated()).isZero();
        assertThat(stored("1").getBoardWorkMode()).isEqualTo(WorkMode.HYBRID);
        assertThat(stored("1").getContentHash()).isEqualTo(before.getContentHash());
        assertThat(stored("1").getChanges()).isEqualTo(before.getChanges() + 1);
    }

    @Test
    void failedFetchClosesNothing() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        when(greenhouseClient.fetchPostings("n26")).thenThrow(new RestClientException("Greenhouse is down"));
        CompanySyncResult result = syncN26();

        assertThat(result.error()).isEqualTo("Greenhouse is down");
        assertThat(stored("1").getClosedAt()).isNull();
    }

    @Test
    void failedSaveDoesNotStopTheOtherCompanies() {
        // PostgreSQL refuses the null character, so saving n26 fails
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Java Developer \0", "Berlin"));
        when(greenhouseClient.fetchPostings("monzo")).thenReturn(List.of(posting("3", "Go Developer", "Paris")));

        List<CompanySyncResult> results = syncService.syncAll();

        assertThat(results).filteredOn(result -> result.error() != null)
                .extracting(CompanySyncResult::company).containsExactly("n26");
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("3");
    }

    @Test
    void companiesAlreadySyncedTodayAreLeftAlone() {
        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void onlyTheFailedCompanyIsRetriedAndAtMostThreeTimes() {
        when(greenhouseClient.fetchPostings("n26")).thenThrow(new RestClientException("Greenhouse is down"));

        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).containsExactly("n26");
        assertThat(syncDue()).containsExactly("n26");
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void retryThatWorksEndsTheRetries() {
        when(greenhouseClient.fetchPostings("n26")).thenThrow(new RestClientException("Greenhouse is down"));
        syncDue();

        doReturn(List.of(posting("1", "Java Developer", "Berlin"))).when(greenhouseClient).fetchPostings("n26");
        assertThat(syncDue()).containsExactly("n26");

        assertThat(stored("1").isOpen()).isTrue();
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void alertIsLoggedOnlyAfterThreeDaysOfFailures(CapturedOutput output) {
        when(greenhouseClient.fetchPostings("n26")).thenThrow(new RestClientException("Greenhouse is down"));

        syncDue();
        assertThat(output).doesNotContain("FAILING FOR");

        jdbcTemplate.update("UPDATE company SET failing_since = now() - INTERVAL '4 days' WHERE board_slug = 'n26'");
        syncDue();
        assertThat(output).contains("Sync n26: FAILING FOR 4 DAYS");
    }

    @Test
    void failedSaveIsRetriedToo() {
        boardReturns(posting("1", "Java Developer \0", "Berlin"));

        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).containsExactly("n26");
    }

    @Test
    void savedPostingThatBecomesInvalidIsSkippedNotClosed() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        boardReturns(posting("1", "Java Developer", null));
        CompanySyncResult result = syncN26();

        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.closed()).isZero();
        assertThat(stored("1").getLocation()).isEqualTo("Berlin");
    }

    @Test
    void otherRolesAreNeverSaved() {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Product Marketing Manager", "Berlin"));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 2, 1, 0, 0, 0, 1, 0, null));
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("1");
    }

    @Test
    void savedPostingThatStopsBeingADeveloperRoleIsClosed() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        boardReturns(posting("1", "Product Marketing Manager", "Berlin"));

        assertThat(syncN26().closed()).isEqualTo(1);
        assertThat(stored("1").getClosedAt()).isNotNull();
    }

    @Test
    void rolesWhereAVisaIsNeededAreNeverSaved() {
        boardReturns(posting("1", "Java Developer", "London; Berlin"), posting("2", "Java Developer", "New York"),
                posting("3", "Java Developer", "Remote"));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 3, 2, 0, 0, 0, 0, 1, null));
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId)
                .containsExactlyInAnyOrder("1", "3");
    }

    @Test
    void savedPostingThatMovesWhereAVisaIsNeededIsClosed() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        boardReturns(posting("1", "Java Developer", "London"));

        assertThat(syncN26().closed()).isEqualTo(1);
        assertThat(stored("1").getClosedAt()).isNotNull();
    }

    @Test
    void leverCompaniesAreSyncedToo() {
        when(leverClient.fetchPostings("pigment")).thenReturn(List.of(posting("a-1", "Java Developer", "Paris; Lyon")));

        syncService.syncAll();

        assertThat(stored("a-1").getLocation()).isEqualTo("Paris; Lyon");
        assertThat(stored("a-1").isOpen()).isTrue();
    }

    /** The number for the README: also the postings that are left out, but not the ones of a company that failed. */
    @Test
    void theEndOfTheSyncSaysHowManyPostingsWereDownloaded(CapturedOutput output) {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Product Marketing Manager", "Berlin"),
                posting("3", "Java Developer", "New York"), posting("4", "Go Developer", null));
        when(leverClient.fetchPostings("pigment")).thenReturn(List.of(posting("a-1", "Java Developer", "Paris")));
        when(greenhouseClient.fetchPostings("monzo")).thenThrow(new RestClientException("Greenhouse is down"));

        syncService.syncAll();

        assertThat(output).contains("Sync finished: 5 postings downloaded from " + (allCompanies() - 1)
                + " companies before any filter, failed companies: 1");
    }

    private int allCompanies() {
        return (int) companyRepository.count();
    }

    private void boardReturns(FetchedPosting... postings) {
        when(greenhouseClient.fetchPostings("n26")).thenReturn(List.of(postings));
    }

    private List<String> syncDue() {
        return syncService.syncDue().stream().map(CompanySyncResult::company).toList();
    }

    private CompanySyncResult syncN26() {
        return syncService.syncAll().stream()
                .filter(result -> result.company().equals("n26"))
                .findFirst()
                .orElseThrow();
    }

    private JobPosting stored(String externalId) {
        return jobPostingRepository.findAll().stream()
                .filter(posting -> posting.getExternalId().equals(externalId))
                .findFirst()
                .orElseThrow();
    }

    private static FetchedPosting posting(String id, String title, String location) {
        return new FetchedPosting(id, title, location, null, "<p>We build things.</p>", "https://example.com/" + id,
                PUBLISHED, null);
    }
}
