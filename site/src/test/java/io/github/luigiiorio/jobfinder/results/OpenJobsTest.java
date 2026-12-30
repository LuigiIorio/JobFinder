package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Facts;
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
        return new AnalyzedPosting(id, analysis, AnalysisStatus.DONE, "Developer " + id, "https://example.com/" + id, now, now, 1L, "N26", now, null, null, null);
    }
}
