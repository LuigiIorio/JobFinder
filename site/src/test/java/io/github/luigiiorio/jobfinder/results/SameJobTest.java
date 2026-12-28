package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.filter.FilterMode;
import io.github.luigiiorio.jobfinder.filter.FilterName;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.results.JobGroup.Place;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** One card for the same job in many places. */
class SameJobTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    private final AnalysisRepository repository = mock(AnalysisRepository.class);
    private final SyncSchedule schedule = mock(SyncSchedule.class);
    private final ResultsService service = new ResultsService(repository, schedule, "Europe/Rome");
    private final FilterSettings filters = new FilterSettings();

    @BeforeEach
    void allChecked() {
        when(schedule.lastSyncTime(NOW.minusSeconds(3600))).thenReturn(NOW.minusSeconds(7200));
    }

    @Test
    void theSameJobInManyPlacesIsOneCardWithOneRowForEachAd() {
        ads(ad(1, "Go Developer", "ES", 3, "Go", "Kafka"), ad(2, "Other Developer", "IT", 3, "Go"), ad(3, " go developer ", "DE", 3, "Kafka", "Go", "Docker"));

        ResultsPage page = page(Marks.NONE, null);

        assertThat(page.shown()).isEqualTo(2);
        assertThat(page.beforeFilters()).isEqualTo(2);
        JobGroup job = page.cards().getFirst();
        assertThat(job.places()).extracting(Place::name).containsExactly("Germany", "Spain");
        assertThat(job.places()).extracting(place -> place.ad().url()).containsExactly("https://example.com/3", "https://example.com/1");
        assertThat(job.card().years()).isEqualTo("3+ years");
        assertThat(job.card().techStack()).containsExactly("Kafka", "Go", "Docker"); // the longest list
        assertThat(page.cards().getLast().isInManyPlaces()).isFalse();
    }

    /** MongoDB has four different jobs called "Senior Software Engineer". */
    @Test
    void theSameTitleWithOtherTechnologiesIsAnotherJob() {
        ads(ad(1, "Go Developer", "IE", 3, "MongoDB", "Java"), ad(2, "Go Developer", "DE", 3, "MongoDB", "C++", "Rust"),
                ad(3, "Go Developer", "PL", 3));

        assertThat(page(Marks.NONE, null).cards()).hasSize(3).noneMatch(JobGroup::isInManyPlaces);
    }

    @Test
    void aFactThatIsNotTheSameEverywhereIsOnTheRows() {
        ads(ad(1, "Go Developer", "ES", 3, "Go"), ad(2, "Go Developer", "IT", 5, "Go"), ad(3, "Go Developer", "DE", null, "Go"));

        JobGroup job = page(Marks.NONE, null).cards().getFirst();

        assertThat(job.card().years()).isNull();
        assertThat(job.card().workMode()).isEqualTo("Remote");
        assertThat(job.places()).extracting(Place::differences)
                .containsExactly(List.of(), List.of("5+ years of experience"), List.of("3+ years of experience"));
    }

    /** The level is an estimate: the most frequent one is for all the places, and the highest one if they are equal. */
    @Test
    void theJobHasOneLevelInAllThePlaces() {
        ads(level(ad(1, "Go Developer", "BE", 3, "Go"), Seniority.MID), level(ad(2, "Go Developer", "FR", 3, "Go"), Seniority.SENIOR),
                level(ad(3, "Go Developer", "DE", 3, "Go"), Seniority.SENIOR), ad(4, "Go Developer", "ES", 3, "Go"));

        JobGroup job = page(Marks.NONE, null).cards().getFirst();
        assertThat(job.card().level()).isEqualTo("Senior");
        assertThat(job.places()).hasSize(4).allMatch(place -> place.differences().isEmpty());
        // Two places left after a mark, one Mid and one Senior: the level is still the one of the whole job
        assertThat(page(marks(2L, SavedJobStatus.HIDDEN), null).cards().getFirst().card().level()).isEqualTo("Senior");

        filters.filterLevels(List.of(Seniority.SENIOR));
        assertThat(page(Marks.NONE, null).cards().getFirst().places()).hasSize(4);
        filters.filterLevels(List.of(Seniority.MID));
        assertThat(page(Marks.NONE, null).cards()).isEmpty();
    }

    @Test
    void ifTwoLevelsAreEquallyFrequentTheHighestCounts() {
        AnalyzedPosting mid = level(ad(1, "Go Developer", "BE", 3, "Go"), Seniority.MID);
        AnalyzedPosting senior = level(ad(2, "Go Developer", "FR", 3, "Go"), Seniority.SENIOR);

        assertThat(SameJob.level(List.of(mid, senior))).isEqualTo(Seniority.SENIOR);
        assertThat(SameJob.level(List.of(senior, mid))).isEqualTo(Seniority.SENIOR);
        assertThat(SameJob.level(List.of(ad(3, "Go Developer", "DE", 3, "Go")))).isNull();
    }

    /** Elastic writes "Spain, Portugal or Greece" in all the three ads. */
    @Test
    void ifTheAdsNameTheSamePlacesTheJobBoardSaysWhichOneIsIt() {
        ads(ad(1, "Go Developer", "ES", 3, "Go"), ad(2, "Go Developer", "ES", 3, "Go"));

        assertThat(page(Marks.NONE, null).cards().getFirst().places()).extracting(Place::name).containsExactly("Board 1", "Board 2");
    }

    @Test
    void theFiltersChooseThePlacesAndAJobIsCountedOnce() {
        filters.filterYears(null, 3, FilterMode.STRICT);
        ads(ad(1, "Go Developer", "ES", 3, "Go"), ad(2, "Go Developer", "IT", 8, "Go"), // only Spain is shown
                ad(3, "C Developer", "ES", 8, "C"), ad(4, "C Developer", "IT", null, "C"), ad(5, "C Developer", "DE", null, "C")); // hidden, once

        ResultsPage page = page(Marks.NONE, null);

        assertThat(page.shown()).isEqualTo(1);
        assertThat(page.beforeFilters()).isEqualTo(2);
        assertThat(page.cards().getFirst().places()).extracting(Place::name).containsExactly("Spain");
        assertThat(page.hidden()).isEqualTo(new HiddenJobs(1, Map.of(FilterName.YEARS, 1L)));
    }

    /** A mark is for one place: the other places stay, so no job is lost. */
    @Test
    void aMarkIsOnlyForItsPlace() {
        ads(ad(1, "Go Developer", "ES", 3, "Go"), ad(2, "Go Developer", "IT", 3, "Go"), ad(3, "Go Developer", "DE", 3, "Go"));
        Marks hidden = marks(1L, SavedJobStatus.HIDDEN);

        // Just after the click its row is still there, to undo
        ResultsPage page = page(hidden, 1L);
        assertThat(page.justMarked().id()).isEqualTo(1L);
        assertThat(page.shown()).isEqualTo(1);
        assertThat(page.cards().getFirst().places()).extracting(Place::name).containsExactly("Germany", "Italy", "Spain");

        assertThat(page(hidden, null).cards().getFirst().places()).extracting(Place::name).containsExactly("Germany", "Italy");
        assertThat(page(hidden, null).cards().getFirst().similar()).isNull();
        assertThat(page(marks(1L, SavedJobStatus.APPLIED), null).cards().getFirst().similar().id()).isEqualTo(1L);
    }

    /** While a company moves from one job board to the other, the same ads are on both. */
    @Test
    void aJobOnTwoJobBoardsIsThereOnce() {
        ads(onAnotherBoard(ad(4, "Go Developer", "ES", 3, "Go")), ad(1, "Go Developer", "ES", 3, "Go"),
                onAnotherBoard(ad(5, "Go Developer", "IT", 3, "Go")));

        ResultsPage page = page(Marks.NONE, null);

        assertThat(page.shown()).isEqualTo(1);
        // The first one found, and the place that is only on the other job board
        assertThat(page.cards().getFirst().places()).extracting(place -> place.ad().id()).containsExactly(5L, 1L);
        assertThat(page.cards().getFirst().places()).extracting(Place::name).containsExactly("Italy", "Spain");
    }

    @Test
    void aHiddenJobDoesNotComeBackFromTheOtherJobBoard() {
        ads(ad(1, "Go Developer", "ES", 3, "Go"), onAnotherBoard(ad(4, "Go Developer", "ES", 3, "Go")));

        assertThat(page(marks(1L, SavedJobStatus.HIDDEN), null).cards()).isEmpty();
        assertThat(page(marks(4L, SavedJobStatus.HIDDEN), null).cards()).isEmpty();
    }

    private static AnalyzedPosting onAnotherBoard(AnalyzedPosting p) {
        return new AnalyzedPosting(p.id(), p.analysis(), p.status(), p.title(), p.url(), p.publishedAt(), p.firstSeenAt(), p.lastSeenAt(), 2L,
                p.company(), p.companyFirstSyncedAt(), p.companySyncedAt(), p.companyFailingSince(), p.boardWorkMode(), p.boardLocation());
    }

    private ResultsPage page(Marks marks, Long justMarked) {
        return service.page(NOW, null, filters, marks, justMarked);
    }

    private static Marks marks(Long id, SavedJobStatus status) {
        String url = "https://example.com/" + id;
        return new Marks(List.of(new MarkedJob(id, status, "Go Developer", "N26", url, false, "10 Dec 2026")),
                Map.of(id, new PostingName(id, "Go Developer", "N26", url, null)));
    }

    private void ads(AnalyzedPosting... ads) {
        when(repository.findOpenPostings()).thenReturn(List.of(ads));
    }

    private static AnalyzedPosting level(AnalyzedPosting ad, Seniority level) {
        Facts facts = ad.analysis().facts();
        ad.analysis().update(new Facts(true, facts.countries(), facts.cities(), facts.minYears(), level, facts.requiredLanguages(), null,
                facts.workMode(), null, facts.techStack(), Map.of()), "claude-opus-5-6", NOW);
        return ad;
    }

    private static AnalyzedPosting ad(long id, String title, String country, Integer years, String... technologies) {
        Analysis analysis = new Analysis(MadeUpAd.of(id, title, NOW).posting(mock(Company.class)));
        analysis.update(new Facts(true, List.of(country), List.of(), years, null, List.of(), null, WorkMode.REMOTE, null,
                List.of(technologies), Map.of()), "claude-opus-5-6", NOW);
        return new AnalyzedPosting(id, analysis, AnalysisStatus.DONE, title, "https://example.com/" + id, NOW, NOW, NOW, 1L, "N26", NOW, NOW,
                null, null, "Board " + id);
    }
}
