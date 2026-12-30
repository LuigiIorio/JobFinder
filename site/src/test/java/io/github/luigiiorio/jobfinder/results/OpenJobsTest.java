package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Moving;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.junit.jupiter.api.Test;

/** When the open jobs are read from the database: with thousands of ads it is the slowest part of a page. */
class OpenJobsTest {

    private final AnalysisRepository repository = mock(AnalysisRepository.class);

    @Test
    void theyAreReadAgainOnlyIfSomethingChanged() {
        ResultsService service = keptFor(Duration.ZERO);
        inTheDatabase("1", 1);
        assertThat(jobs(service)).isEqualTo(1);
        assertThat(jobs(service)).isEqualTo(1);
        verify(repository, times(1)).findOpenPostings();

        inTheDatabase("2", 2);
        assertThat(jobs(service)).isEqualTo(2);
        assertThat(jobs(service)).isEqualTo(2);
        verify(repository, times(2)).findOpenPostings();
    }

    @Test
    void forAMomentTheSiteDoesNotEvenLook() {
        ResultsService service = keptFor(Duration.ofHours(1));
        inTheDatabase("1", 1);
        assertThat(jobs(service)).isEqualTo(1);

        inTheDatabase("2", 2);
        assertThat(jobs(service)).isEqualTo(1);
        verify(repository, times(1)).version();
    }

    @Test
    void aChangeThatArrivesWhileTheyAreReadIsNotLost() {
        ResultsService service = keptFor(Duration.ZERO);
        when(repository.version()).thenReturn("1");
        when(repository.findOpenPostings()).thenAnswer(call -> {
            inTheDatabase("2", 2);
            return ads(1);
        });
        assertThat(jobs(service)).isEqualTo(1);
        assertThat(jobs(service)).isEqualTo(2);
    }

    @Test
    void thePageWithAllTheListsCountsAgainOnlyIfSomethingChanged() {
        ResultsService service = keptFor(Duration.ZERO);
        inTheDatabase("1", 1);
        Map<String, Long> first = service.jobsOfTheListPages();
        assertThat(service.jobsOfTheListPages()).isSameAs(first);

        inTheDatabase("2", 2);
        assertThat(service.jobsOfTheListPages()).isNotSameAs(first);
    }

    /** Two visitors with the same filters: the second one does not wait for all the jobs to be compared again. */
    @Test
    void theSameListIsChosenOnlyOnceUntilSomethingChanges() {
        ResultsService service = keptFor(Duration.ofHours(1));
        inTheDatabase("1", 1);
        FilterSettings filters = spy(new FilterSettings(null, null, null, List.of(Seniority.JUNIOR), null, null, null));
        Instant now = Instant.now();
        service.count(now, filters, Marks.NONE);
        service.count(now, filters, Marks.NONE);
        verify(filters, times(1)).unanswered(any(), any(), any(), any(), any());

        // "Last 24 hours" moves on with the clock
        service.count(now.plus(Duration.ofHours(1)), filters, Marks.NONE);
        verify(filters, times(2)).unanswered(any(), any(), any(), any(), any());

        // Who has marks has a list of their own
        Marks marks = new Marks(List.of(), Map.of());
        service.count(now, filters, marks);
        service.count(now, filters, marks);
        verify(filters, times(4)).unanswered(any(), any(), any(), any(), any());
    }

    @Test
    void aListIsChosenAgainWhenAnAdChanges() {
        ResultsService service = keptFor(Duration.ofMillis(200));
        inTheDatabase("1", 1);
        Instant now = Instant.now();
        assertThat(service.count(now, FilterSettings.NONE, Marks.NONE)).isEqualTo(1);

        inTheDatabase("2", 2);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(service.count(now, FilterSettings.NONE, Marks.NONE)).isEqualTo(2));
    }

    /** An ad next to the list: only its job is compared with the filters, not all of them. */
    @Test
    void anAdOpensWithoutLookingAtTheOtherJobs() {
        ResultsService service = keptFor(Duration.ofHours(1));
        inTheDatabase("1", 5);
        FilterSettings filters = spy(new FilterSettings(null, null, null, List.of(Seniority.JUNIOR), null, null, null));
        when(repository.findToShow(3L)).thenReturn(Optional.empty());

        service.ad(3L, Instant.now(), new ListAddress(null, null, true, null), filters, Marks.NONE);

        verify(filters, times(1)).unanswered(any(), any(), any(), any(), any());
    }

    private void inTheDatabase(String version, int ads) {
        when(repository.version()).thenReturn(version);
        // Not when(...): a test changes the ads while this method is answering
        doReturn(ads(ads)).when(repository).findOpenPostings();
    }

    private ResultsService keptFor(Duration time) {
        return new ResultsService(repository, new SyncSchedule(List.of("07:00", "19:00"), "Europe/Berlin"), "Europe/Berlin", time);
    }

    private static long jobs(ResultsService service) {
        return service.count(Instant.now(), FilterSettings.NONE, Marks.NONE);
    }

    private static List<AnalyzedPosting> ads(int howMany) {
        return LongStream.rangeClosed(1, howMany).mapToObj(OpenJobsTest::ad).toList();
    }

    private static AnalyzedPosting ad(long id) {
        Instant now = Instant.now();
        Analysis analysis = new Analysis(MadeUpAd.of(id, "Developer " + id, now).posting(mock(Company.class)));
        analysis.update(new Facts(true, List.of("DE"), List.of("Berlin"), null, null, List.of(), null, null, null, List.of(), Map.of()), "model", now);
        return new AnalyzedPosting(id, analysis, AnalysisStatus.DONE, "Developer " + id, "https://example.com/" + id, now, now, 1L, "N26", now, null, null, null, (Moving) null);
    }
}
