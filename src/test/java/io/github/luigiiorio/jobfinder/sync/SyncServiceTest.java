package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClientException;

/** Runs the sync on a real PostgreSQL, with fake Greenhouse answers. Companies come from migration V2. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SyncServiceTest {

    private static final Instant PUBLISHED = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    SyncService syncService;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @MockitoBean
    GreenhouseClient greenhouseClient; // boards we don't set up return an empty list

    @BeforeEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
    }

    @Test
    void savesNewPostingsAndSkipsInvalidOnes() {
        boardReturns(posting("1", "Java Developer", "Berlin"), posting("2", "Go Developer", null));

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 1, 0, 0, 1, 0, null));
        assertThat(jobPostingRepository.findAll()).extracting(JobPosting::getExternalId).containsExactly("1");
    }

    @Test
    void sameDataAgainOnlyMovesLastSeen() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        Instant firstSeen = stored("1").getLastSeenAt();

        CompanySyncResult result = syncN26();

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 0, 0, 0, 0, 0, null));
        assertThat(stored("1").getLastSeenAt()).isAfter(firstSeen);
    }

    @Test
    void changedContentCountsAsUpdated() {
        boardReturns(posting("1", "Java Developer", "Berlin"));
        syncN26();
        String oldHash = stored("1").getContentHash();

        boardReturns(posting("1", "Java Developer", "London"));
        CompanySyncResult result = syncN26();

        assertThat(result.updated()).isEqualTo(1);
        assertThat(stored("1").getLocation()).isEqualTo("London");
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

        assertThat(result).isEqualTo(new CompanySyncResult("n26", 1, 0, 0, 0, 1, null));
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

    private void boardReturns(FetchedPosting... postings) {
        when(greenhouseClient.fetchPostings("n26")).thenReturn(List.of(postings));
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
        return new FetchedPosting(id, title, location, "<p>We build things.</p>", "https://example.com/" + id,
                PUBLISHED);
    }
}
