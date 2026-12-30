package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.Company;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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

    @MockitoSpyBean
    SyncSchedule schedule;

    @MockitoBean
    GreenhouseClient greenhouseClient; // boards we don't set up return an empty list

    @MockitoBean
    LeverClient leverClient; // same here

    @MockitoBean
    LeverEuropeClient leverEuropeClient; // same here

    @MockitoBean
    AshbyClient ashbyClient; // same here

    @BeforeEach
    void emptyDatabase() {
        isA(greenhouseClient, AtsType.GREENHOUSE);
        isA(leverClient, AtsType.LEVER);
        isA(leverEuropeClient, AtsType.LEVER_EUROPE);
        isA(ashbyClient, AtsType.ASHBY);
        jobPostingRepository.deleteAll();
        jdbcTemplate.update("UPDATE company SET last_synced_at = NULL, failing_since = NULL, last_failed_at = NULL, failed_attempts = 0, "
                + "switched_off_at = NULL WHERE board_slug <> 'researchgate'");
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

    /** A company that hires nobody any more, or a mistake of the job board: the next start asks again, and only then the ads are closed. */
    @Test
    void anEmptyListClosesTheAdsOnlyTheSecondTime(CapturedOutput output) {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncDue();
        jdbcTemplate.update("UPDATE company SET last_synced_at = now() - INTERVAL '13 hours' WHERE board_slug = 'n26'");

        boardReturns();
        assertThat(syncDue()).containsExactly("n26");
        assertThat(stored("1").isOpen()).isTrue();
        assertThat(output).contains("Sync n26: no jobs");

        assertThat(syncDue()).containsExactly("n26");
        assertThat(stored("1").isOpen()).isFalse();
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void anEmptyListSentByMistakeClosesNothing() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        for (int i = 0; i < 2; i++) {
            boardReturns();
            syncN26();
            boardReturns(posting("1", "Java Developer", "Berlin"));
            syncN26();
        }

        assertThat(stored("1").isOpen()).isTrue();
        assertThat(stored("1").getChanges()).isEqualTo(1); // never closed, not even for a moment
    }

    @Test
    void failedFetchClosesNothing() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenThrow(new RestClientException("Greenhouse is down"));
        CompanySyncResult result = syncN26();

        assertThat(result.error()).isEqualTo("Greenhouse is down");
        assertThat(stored("1").getClosedAt()).isNull();
    }

    /** The job board changed its answers, or they are broken: the ads that we have are not gone. */
    @Test
    void jobsWithoutTheirIdCloseNothing() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();

        for (String noId : new String[] {null, " "}) {
            boardReturns(posting(noId, "Java Developer", "Berlin"));
            CompanySyncResult result = syncN26();
            assertThat(stored("1").isOpen()).isTrue();
            assertThat(result.error()).contains("without its external_id");
        }
    }

    @Test
    void failedSaveDoesNotStopTheOtherCompanies() {
        boardReturns(posting("1", "Java Developer", "Berlin"), thatCannotBeSaved("2"));
        when(greenhouseClient.fetchPostings(eq("monzo"), any())).thenReturn(List.of(posting("3", "Go Developer", "Paris")));

        List<CompanySyncResult> results = syncService.syncAll();

        assertThat(results).filteredOn(result -> result.error() != null)
                .extracting(CompanySyncResult::company).containsExactly("n26");
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("3");
    }

    /** PostgreSQL refuses the null character: one of them stopped all the ads of the company. */
    @Test
    void theNullCharacterIsTakenAway() {
        boardReturns(new FetchedPosting("1\0", "Java\0 Developer", "Ber\0lin", "D\0E", "<p>We build\0 things.</p>", "https://example.com/\0" + "1",
                PUBLISHED, null), posting("2", "Kotlin Developer", "Berlin"));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 2, 2, 0, 0, 0, 0, 0, null));
        assertThat(stored("1")).extracting("title", "location", "description", "url")
                .containsExactly("Java Developer", "Berlin", "<p>We build things.</p>", "https://example.com/1");
    }

    @Test
    void companiesAlreadySyncedTodayAreLeftAlone() {
        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void onlyTheFailedCompanyIsRetriedAndAtMostThreeTimes() {
        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenThrow(new RestClientException("Greenhouse is down"));

        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).containsExactly("n26");
        assertThat(syncDue()).containsExactly("n26");
        assertThat(syncDue()).isEmpty();
    }

    @Test
    void retryThatWorksEndsTheRetries() {
        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenThrow(new RestClientException("Greenhouse is down"));
        syncDue();

        doReturn(List.of(posting("1", "Java Developer", "Berlin"))).when(greenhouseClient).fetchPostings(eq("n26"), any());
        assertThat(syncDue()).containsExactly("n26");

        assertThat(stored("1").isOpen()).isTrue();
        assertThat(syncDue()).isEmpty();
    }

    /** It closed its page, or it changed system: nobody has to be called for that. */
    @Test
    void aCompanyThatIsNotThereIsSwitchedOffAfterSevenDays(CapturedOutput output) {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenThrow(new RestClientException("404"));

        failingFor(6, "n26");
        assertThat(syncN26().error()).isEqualTo("404");
        assertThat(stored("1").isOpen()).isTrue();
        assertThat(n26().isSwitchedOff()).isFalse();

        failingFor(7, "n26");
        syncN26();
        assertThat(n26().isSwitchedOff()).isTrue();
        assertThat(n26().message().switchedOffAt()).isNotNull();
        assertThat(stored("1").isOpen()).isFalse();
        assertThat(output).contains("Sync n26: switched off after 7 days").doesNotContain(" ERROR ");

        assertThat(syncService.syncAll()).extracting(CompanySyncResult::company).doesNotContain("n26");
    }

    /** Then the problem is not the companies: switching them all off would empty the site. */
    @Test
    void noCompanyIsSwitchedOffWhenItsWholeJobBoardFails(CapturedOutput output) {
        when(greenhouseClient.fetchPostings(anyString(), any())).thenThrow(new RestClientException("Greenhouse is down"));
        jdbcTemplate.update("UPDATE company SET failing_since = now() - INTERVAL '8 days', last_synced_at = now() - INTERVAL '8 days' "
                + "WHERE ats_type = 'GREENHOUSE'");
        doReturn(Instant.now().minusSeconds(60)).when(schedule).lastSyncTime(any());

        syncDue();

        assertThat(switchedOff()).containsExactly("researchgate");
        assertThat(output).contains(" ERROR ").contains("GREENHOUSE: " + companiesOn("GREENHOUSE") + " COMPANIES WITHOUT A SYNC");
    }

    /** One email for each scheduled sync, not one every hour. */
    @Test
    void theLaterStartsDoNotRepeatTheAlert(CapturedOutput output) {
        when(greenhouseClient.fetchPostings(anyString(), any())).thenThrow(new RestClientException("Greenhouse is down"));
        jdbcTemplate.update("UPDATE company SET last_synced_at = now() - INTERVAL '8 days'");
        doReturn(Instant.now().minusSeconds(7200)).when(schedule).lastSyncTime(any());

        syncDue();

        assertThat(output).doesNotContain(" ERROR ");
    }

    @Test
    void postingsThatCannotBeSavedForThreeDaysAreAnAlert(CapturedOutput output) {
        boardReturns(thatCannotBeSaved("1"));
        syncDue();
        assertThat(output).doesNotContain(" ERROR ");

        failingFor(8, "n26");
        syncDue();
        assertThat(output).contains("Sync n26: ITS POSTINGS CANNOT BE SAVED FOR 8 DAYS");
        assertThat(n26().isSwitchedOff()).isFalse();
    }

    @Test
    void failedSaveIsRetriedToo() {
        boardReturns(thatCannotBeSaved("1"));

        assertThat(syncDue()).hasSize(allCompanies());
        assertThat(syncDue()).containsExactly("n26");
    }

    /** It would be the link of "Apply". */
    @Test
    void aLinkThatIsNotAWebAddressIsSkipped() {
        boardReturns(new FetchedPosting("1", "Java Developer", "Berlin", null, "<p>We build things.</p>", "javascript:alert(1)", PUBLISHED, null),
                new FetchedPosting("2", "Java Developer", "Berlin", null, "<p>We build things.</p>", "HTTPS://example.com/2", PUBLISHED, null));
        CompanySyncResult result = syncN26();

        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.saved()).isEqualTo(1);
    }

    /** Kafka would refuse it, and with it all the ads after it. The longest one that we take goes through Kafka in KafkaDownTest. */
    @Test
    void anAdTooLongForKafkaIsSkipped() {
        boardReturns(withText("1", "x".repeat(SyncService.LONGEST_TEXT + 1)), withText("2", "x".repeat(SyncService.LONGEST_TEXT)));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 2, 1, 0, 0, 1, 0, 0, null));
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("2");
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

    /** Also if it was saved before this rule. */
    @Test
    void anAdThatOnlyCollectsCvsIsNeverSavedAndASavedOneIsClosed() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        jdbcTemplate.update("UPDATE job_posting SET title = 'Join our Software Engineer Talent Network'");

        boardReturns(posting("1", "Join our Software Engineer Talent Network", "Berlin"), posting("2", "Software Engineer - Open Application", "Berlin"));
        CompanySyncResult result = syncN26();

        assertThat(result.filtered()).isEqualTo(2);
        assertThat(result.closed()).isEqualTo(1);
        assertThat(jobPostingRepository.findAll()).hasSize(1);
    }

    /** The title filter became stricter on 28 December 2026: what was saved before stays until the company takes it away. */
    @Test
    void aPostingSavedWithAWiderFilterStays() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        jdbcTemplate.update("UPDATE job_posting SET title = 'Data Scientist'");

        boardReturns(posting("1", "Data Scientist", "Berlin"), posting("2", "Data Scientist", "Berlin"));
        CompanySyncResult result = syncN26();

        assertThat(result.closed()).isZero();
        assertThat(result.filtered()).isEqualTo(1);
        assertThat(stored("1").isOpen()).isTrue();
        assertThat(jobPostingRepository.findAll()).hasSize(1);

        boardReturns(posting("3", "Cook", "Berlin"));
        assertThat(syncN26().closed()).isEqualTo(1);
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
        when(leverClient.fetchPostings(eq("pigment"), any())).thenReturn(List.of(posting("a-1", "Java Developer", "Paris; Lyon")));

        syncService.syncAll();

        assertThat(stored("a-1").getLocation()).isEqualTo("Paris; Lyon");
        assertThat(stored("a-1").isOpen()).isTrue();
    }

    @Test
    void ashbyCompaniesAreSyncedToo() {
        when(ashbyClient.fetchPostings(eq("n8n"), any())).thenReturn(List.of(posting("b-1", "Java Developer", "Berlin")));

        syncService.syncAll();

        assertThat(stored("b-1").isOpen()).isTrue();
    }

    /** It does not answer, or its answer has changed: the other job boards go on, and it gets only a few requests. */
    @Test
    void aJobBoardThatIsDownDoesNotStopTheOthers(CapturedOutput output) {
        when(ashbyClient.fetchPostings(anyString(), any())).thenThrow(new RestClientException("Ashby is down"));
        boardReturns(posting("1", "Java Developer", "Berlin"));
        when(leverClient.fetchPostings(eq("pigment"), any())).thenReturn(List.of(posting("a-1", "Java Developer", "Paris")));

        List<String> tried = syncDue();

        assertThat(stored("1").isOpen()).isTrue();
        assertThat(stored("a-1").isOpen()).isTrue();
        // Two requests at a time: when the fifth one fails another one can be on its way
        int asked = (int) mockingDetails(ashbyClient).getInvocations().stream().filter(call -> call.getMethod().getName().equals("fetchPostings")).count();
        assertThat(asked).isBetween(5, 6);
        assertThat(tried).hasSize(allCompanies() - companiesOn("ASHBY") + asked);
        assertThat(output).contains("ASHBY does not answer: " + (companiesOn("ASHBY") - asked) + " of its companies wait");

        // It works again: at the next start all of its companies are synced, also the ones that were left out
        doReturn(List.of()).when(ashbyClient).fetchPostings(anyString(), any());
        assertThat(syncDue()).hasSize(companiesOn("ASHBY"));
        assertThat(syncDue()).isEmpty();
    }

    /** The number for the README: also the postings that are left out, but not the ones of a company that failed. */
    @Test
    void theEndOfTheSyncSaysHowManyPostingsWereDownloaded(CapturedOutput output) {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Product Marketing Manager", "Berlin"),
                posting("3", "Java Developer", "New York"), posting("4", "Go Developer", null));
        when(leverClient.fetchPostings(eq("pigment"), any())).thenReturn(List.of(posting("a-1", "Java Developer", "Paris")));
        when(greenhouseClient.fetchPostings(eq("monzo"), any())).thenThrow(new RestClientException("Greenhouse is down"));

        syncService.syncAll();

        assertThat(output).contains("Sync finished: 5 postings downloaded from " + (allCompanies() - 1)
                + " companies before any filter, failed companies: 1");
    }

    /** A saved job stays when it is the title filter that changed, and then it still needs its text. */
    @Test
    void theTextIsNeededForDevelopersAndForTheJobsAlreadySaved() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        jdbcTemplate.update("UPDATE job_posting SET title = 'Cook'");
        AtomicReference<Predicate<String>> textNeeded = new AtomicReference<>();
        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenAnswer(call -> {
            textNeeded.set(call.getArgument(1));
            return List.of(posting("1", "Cook", "Berlin"));
        });

        syncN26();

        assertThat(textNeeded.get()).accepts("Cook", "Go Developer").rejects("Waiter");
        assertThat(stored("1").isOpen()).isTrue();
        assertThat(stored("1").getDescription()).isEqualTo("<p>We build things.</p>");
    }

    /** PostgreSQL has no dates so far away. */
    private static FetchedPosting thatCannotBeSaved(String id) {
        return new FetchedPosting(id, "Java Developer", "Berlin", null, "<p>We build things.</p>", "https://example.com/" + id,
                Instant.parse("+300000-01-01T00:00:00Z"), null);
    }

    private int allCompanies() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM company WHERE switched_off_at IS NULL", Integer.class);
    }

    private int companiesOn(String jobBoard) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM company WHERE ats_type = ? AND switched_off_at IS NULL", Integer.class, jobBoard);
    }

    private static void isA(JobBoard jobBoard, AtsType type) {
        when(jobBoard.type()).thenReturn(type);
        when(jobBoard.requestsTogether()).thenReturn(2);
    }

    private void failingFor(int days, String slug) {
        jdbcTemplate.update("UPDATE company SET failing_since = now() - make_interval(days => ?) WHERE board_slug = ?", days, slug);
    }

    private Company n26() {
        return companyRepository.findAll().stream().filter(company -> company.getBoardSlug().equals("n26")).findFirst().orElseThrow();
    }

    private List<String> switchedOff() {
        return jdbcTemplate.queryForList("SELECT board_slug FROM company WHERE switched_off_at IS NOT NULL", String.class);
    }

    private void boardReturns(FetchedPosting... postings) {
        when(greenhouseClient.fetchPostings(eq("n26"), any())).thenReturn(List.of(postings));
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

    private static FetchedPosting withText(String id, String text) {
        return new FetchedPosting(id, "Java Developer", "Berlin", null, text, "https://example.com/" + id, PUBLISHED, null);
    }

    private static FetchedPosting posting(String id, String title, String location) {
        return new FetchedPosting(id, title, location, null, "<p>We build things.</p>", "https://example.com/" + id,
                PUBLISHED, null);
    }
}
