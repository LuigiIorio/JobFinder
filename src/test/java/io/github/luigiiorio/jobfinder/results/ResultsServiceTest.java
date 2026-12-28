package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.filter.FilterMode;
import io.github.luigiiorio.jobfinder.filter.FilterName;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.junit.jupiter.api.Test;

/** Which postings are shown, and what their cards say. */
class ResultsServiceTest {

    /** 09:00 in Berlin: the sync of 07:00 has surely finished. */
    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");
    private static final Instant THIS_MORNING = Instant.parse("2026-12-10T06:03:00Z");
    private static final Instant FIRST_SYNC = Instant.parse("2026-11-01T18:03:00Z");
    private static final Instant LAST_EVENING = Instant.parse("2026-12-09T18:03:00Z");

    private final AnalysisRepository repository = mock(AnalysisRepository.class);
    private final FilterSettings filters = new FilterSettings();
    private final ResultsService service = new ResultsService(repository,
            new SyncSchedule(List.of("07:00", "19:00"), "Europe/Berlin"), "Europe/Berlin");

    @Test
    void theCardSaysTheFactsInWords() {
        Facts facts = new Facts(true, List.of("FR", "DE"), List.of("Paris", "Berlin"), 2, Seniority.JUNIOR,
                List.of("English", "French"), false, WorkMode.HYBRID, ContractType.FIXED_TERM, List.of("Java"), Map.of());

        JobCard card = onlyCard(posting(facts, AnalysisStatus.DONE));

        assertThat(card).isEqualTo(new JobCard(1L, "Backend Developer", "N26", "https://example.com/1", "10 Dec 2026", null,
                new Freshness("Checked today", false), false, "Paris, Berlin (France, Germany)", null, "2+ years", "Junior",
                "English, French", "Hybrid", "Possible", "Fixed term", List.of("Java"), 0));
    }

    /** An ad with London, Montreal, Singapore and Warsaw: only Warsaw is for who needs no visa. */
    @Test
    void onlyTheAllowedPlacesAreShown() {
        assertThat(place(List.of("GB", "CA", "SG", "PL"), "London", "Montreal", "Singapore", "Warsaw")).isEqualTo("Warsaw (Poland)");
        assertThat(place(List.of("NL", "GB", "EU"), "Amsterdam", "London")).isEqualTo("Amsterdam (Netherlands, anywhere in the EU)");
        assertThat(place(List.of("US", "EU"), "New York City")).isEqualTo("anywhere in the EU");
        assertThat(place(List.of("DE"), "Berlin", "London")).isEqualTo("Berlin (Germany)");
        // A small town: with only allowed countries it is surely there, otherwise it could be anywhere
        assertThat(place(List.of("DE"), "Parsdorf")).isEqualTo("Parsdorf (Germany)");
        assertThat(place(List.of("DE", "GB"), "Parsdorf", "Slough")).isEqualTo("Germany");
        assertThat(place(List.of("GB"), "London")).isEqualTo("outside the countries of JobFinder");
    }

    @Test
    void aSentenceThatNamesAnotherPlaceIsNotShown() {
        assertThat(location("Warsaw, Poland", "GB", "PL")).satisfies(row -> {
            assertThat(row.origin().evidence()).isEqualTo("Warsaw, Poland");
            assertThat(row.placesLeftOut()).isTrue();
        });
        assertThat(location("London, Montreal, Singapore, Warsaw", "GB", "CA", "SG", "PL")).satisfies(row -> {
            assertThat(row.says()).isEqualTo("Poland");
            assertThat(row.origin()).isNull();
            assertThat(row.placesLeftOut()).isTrue();
        });
        assertThat(location("Join us in Warsaw", "PL")).satisfies(row -> {
            assertThat(row.origin().evidence()).isEqualTo("Join us in Warsaw");
            assertThat(row.placesLeftOut()).isFalse();
        });
    }

    @Test
    void theOtherSentencesDoNotNameOutsidePlacesEither() {
        FilterRow relocation = FilterRow.of(posting(new Facts(true, List.of("PL", "GB"), List.of(), null, null, List.of(), null, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(Origin.Source.STATED, "You must live in the United Kingdom or Poland"))), AnalysisStatus.DONE), null, filters)
                .getLast();

        assertThat(relocation.filter()).isEqualTo("Relocation");
        assertThat(relocation.origin()).isNull();
        assertThat(relocation.placesLeftOut()).isTrue();
    }

    private static String place(List<String> countries, String... cities) {
        return Words.place(analysis(new Facts(true, countries, List.of(cities), null, null, List.of(), null, null, null, List.of(), Map.of())));
    }

    private FilterRow location(String sentence, String... countries) {
        return FilterRow.of(posting(new Facts(true, List.of(countries), List.of(), null, null, List.of(), null, null, null, List.of(),
                Map.of(Fact.PLACE, new Origin(Origin.Source.STATED, sentence))), AnalysisStatus.DONE), null, filters).getFirst();
    }

    @Test
    void whatTheAdDoesNotSayStaysEmpty() {
        JobCard card = onlyCard(posting(facts(true, "EU"), AnalysisStatus.DONE));

        assertThat(card.place()).isEqualTo("anywhere in the EU");
        assertThat(card.years()).isNull();
        assertThat(card.level()).isNull();
        assertThat(card.languages()).isNull();
        assertThat(card.workMode()).isNull();
        assertThat(card.relocation()).isNull();
        assertThat(card.contract()).isNull();
    }

    @Test
    void showsOnlyDeveloperJobsInTheAllowedCountries() {
        postings(
                posting(facts(true, "GB", "IT"), AnalysisStatus.DONE),
                posting(facts(false, "IT"), AnalysisStatus.DONE), // not a developer
                posting(facts(true, "GB"), AnalysisStatus.DONE), // a visa is needed
                posting(facts(false), AnalysisStatus.DONE), // surely not a developer, wherever it is
                posting(facts(true), AnalysisStatus.DONE), // unknown place
                posting(facts(null, "IT"), AnalysisStatus.DONE), // unknown role
                posting(facts(true, "IT"), AnalysisStatus.FAILED)); // the new text could not be analyzed

        ResultsPage page = service.page(NOW, null, filters, Marks.NONE, null);

        assertThat(page.cards()).extracting(job -> job.card().place()).containsExactly("Italy");
    }

    /** Only the jobs that weak mode would give back are counted. */
    @Test
    void countsTheJobsHiddenOnlyBecauseTheAdDoesNotSaySomething() {
        filters.filterYears(null, 3, FilterMode.STRICT);
        filters.filterRelocation(FilterMode.STRICT);
        filters.filterLanguages(List.of("English"));
        postings(
                posting(asks(2, false, "English"), AnalysisStatus.DONE), // shown
                posting(asks(2, false), AnalysisStatus.DONE), // no languages: shown, this filter has no strict mode
                posting(asks(null, false, "English"), AnalysisStatus.DONE), // no years
                posting(asks(3, null, "English"), AnalysisStatus.DONE), // no relocation
                posting(asks(null, null, "English"), AnalysisStatus.DONE), // neither: once in the total
                posting(asks(8, null, "English"), AnalysisStatus.DONE), // rejected by the years anyway
                posting(asks(null, null, "Polish"), AnalysisStatus.DONE)); // rejected by the languages anyway

        ResultsPage page = service.page(NOW, null, filters, Marks.NONE, null);

        assertThat(page.cards()).hasSize(2);
        assertThat(page.beforeFilters()).isEqualTo(7);
        assertThat(page.hidden()).isEqualTo(new HiddenJobs(3, Map.of(FilterName.YEARS, 2L, FilterName.RELOCATION, 2L)));
    }

    @Test
    void theTableSaysWhenAJobIsFoundOnlyBecauseItIsRemote() {
        filters.searchCities(List.of("Milan"), FilterMode.STRICT);

        assertThat(locationOutcome("Rome")).isEqualTo("Matches: it is remote, you can do it from there");
        assertThat(locationOutcome("Milan")).isEqualTo("Matches");
    }

    @Test
    void theWorkModeOfTheBoardCountsOnlyWhenTheTextDoesNotSayIt() {
        Facts silent = new Facts(true, List.of("ES"), List.of("Barcelona"), null, null, List.of(), null, null, null, List.of(), Map.of());
        Facts hybrid = new Facts(true, List.of("ES"), List.of("Barcelona"), null, null, List.of(), null, WorkMode.HYBRID, null,
                List.of(), Map.of());

        assertThat(onlyCard(posting(silent, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Remote");
        assertThat(onlyCard(posting(hybrid, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Hybrid");

        // The same for the filter: a job in Barcelona is good for Madrid only if it is remote
        filters.searchCities(List.of("Madrid"), FilterMode.STRICT);
        assertThat(onlyCard(posting(silent, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Remote");
        postings(posting(silent, AnalysisStatus.DONE), posting(silent, AnalysisStatus.DONE, WorkMode.ONSITE),
                posting(hybrid, AnalysisStatus.DONE, WorkMode.REMOTE));
        assertThat(service.page(NOW, null, filters, Marks.NONE, null).cards()).isEmpty();
    }

    private String locationOutcome(String city) {
        return FilterRow.of(posting(new Facts(true, List.of("IT"), List.of(city), null, null, List.of(), null, WorkMode.REMOTE,
                null, List.of(), Map.of()), AnalysisStatus.DONE), null, filters).getFirst().outcome();
    }

    private static Facts asks(Integer years, Boolean residence, String... languages) {
        return new Facts(true, List.of("IT"), List.of(), years, null, List.of(languages), residence, null, null, List.of(), Map.of());
    }

    /** New means found recently by the app: a company can reuse an ad with a very old date. */
    @Test
    void canShowOnlyTheNewJobs() {
        Instant yearsAgo = Instant.parse("2019-05-01T10:00:00Z");
        postings(
                posting("Found a bit before", NOW, NOW.minusSeconds(24 * 3600 + 1), FIRST_SYNC),
                posting("Found long ago", NOW, NOW.minusSeconds(8 * 24 * 3600), FIRST_SYNC),
                posting("Reused ad", yearsAgo, NOW.minusSeconds(24 * 3600), FIRST_SYNC),
                posting("Found now", NOW, NOW, FIRST_SYNC));

        assertThat(titles(1)).containsExactly("Found now", "Reused ad");
        assertThat(titles(7)).containsExactly("Found now", "Reused ad", "Found a bit before");
        assertThat(titles(null)).containsExactly("Found now", "Reused ad", "Found a bit before", "Found long ago");
    }

    @Test
    void forACompanyJustAddedThePublishedDateCounts() {
        Instant yearsAgo = Instant.parse("2019-05-01T10:00:00Z");
        postings(
                posting("Old job of a new company", yearsAgo, THIS_MORNING, THIS_MORNING),
                posting("New job of a new company", NOW.minusSeconds(3600), THIS_MORNING, THIS_MORNING.plusSeconds(1)));

        assertThat(titles(1)).containsExactly("New job of a new company");
    }

    @Test
    void theCardSaysWhenTheJobWasFoundUnlessItWasThereFromTheStart() {
        assertThat(onlyCard(posting("Later", FIRST_SYNC, LAST_EVENING, FIRST_SYNC)).found()).isEqualTo("9 Dec 2026");
        assertThat(onlyCard(posting("From the start", FIRST_SYNC, FIRST_SYNC, FIRST_SYNC)).found()).isNull();
    }

    private List<String> titles(Integer days) {
        return service.page(NOW, days, filters, Marks.NONE, null).cards().stream().map(job -> job.card().title()).toList();
    }

    private static AnalyzedPosting posting(String title, Instant publishedAt, Instant foundAt, Instant firstSync) {
        return new AnalyzedPosting(1L, analysis(facts(true, "IT")), AnalysisStatus.DONE, title, "https://example.com/1",
                publishedAt, foundAt, THIS_MORNING, "N26", firstSync, THIS_MORNING, null, null, null);
    }

    @Test
    void aChangedPostingStaysVisibleWithAWarning() {
        assertThat(onlyCard(posting(facts(true, "IT"), AnalysisStatus.WAITING)).textChanged()).isTrue();
        assertThat(onlyCard(posting(facts(true, "IT"), AnalysisStatus.DONE)).textChanged()).isFalse();
    }

    @Test
    void theFreshnessLabelIsInDays() {
        assertThat(freshness(THIS_MORNING, null, NOW)).isEqualTo(new Freshness("Checked today", false));
        assertThat(freshness(LAST_EVENING, null, NOW).text()).isEqualTo("Checked yesterday");
        assertThat(freshness(LAST_EVENING.minusSeconds(2 * 24 * 3600), null, NOW).text()).isEqualTo("Checked 3 days ago");
    }

    @Test
    void theFreshnessLabelWarnsWhenTheLastSyncDidNotWork() {
        assertThat(freshness(LAST_EVENING, null, NOW).late()).isTrue();
        assertThat(freshness(LAST_EVENING, THIS_MORNING, NOW).late()).isTrue();
        // Before 07:00 nothing is late, and just after it the sync is still running
        assertThat(freshness(LAST_EVENING, null, Instant.parse("2026-12-10T05:00:00Z")).late()).isFalse();
        assertThat(freshness(LAST_EVENING, null, Instant.parse("2026-12-10T06:05:00Z")).late()).isFalse();
        assertThat(freshness(LAST_EVENING, THIS_MORNING, Instant.parse("2026-12-10T06:05:00Z")).late()).isTrue();
    }

    private Freshness freshness(Instant syncedAt, Instant failingSince, Instant now) {
        postings(new AnalyzedPosting(1L, analysis(facts(true, "IT")), AnalysisStatus.DONE, "Backend Developer",
                "https://example.com/1", NOW, FIRST_SYNC, syncedAt, "N26", FIRST_SYNC, syncedAt, failingSince, null, null));
        return service.page(now, null, filters, Marks.NONE, null).cards().getFirst().card().freshness();
    }

    private JobCard onlyCard(AnalyzedPosting posting) {
        postings(posting);
        List<JobGroup> cards = service.page(NOW, null, filters, Marks.NONE, null).cards();
        assertThat(cards).hasSize(1);
        return cards.getFirst().card();
    }

    /** Different jobs, also when the test gives them the same title: the same job in many places is in SameJobTest. */
    private void postings(AnalyzedPosting... postings) {
        when(repository.findOpenPostings()).thenReturn(IntStream.range(0, postings.length).mapToObj(i -> i == 0 ? postings[i]
                : withTitle(postings[i], postings[i].title().equals("Backend Developer") ? "Backend Developer " + i : postings[i].title())).toList());
    }

    private static AnalyzedPosting withTitle(AnalyzedPosting p, String title) {
        return new AnalyzedPosting(p.id(), p.analysis(), p.status(), title, p.url(), p.publishedAt(), p.firstSeenAt(), p.lastSeenAt(), p.company(),
                p.companyFirstSyncedAt(), p.companySyncedAt(), p.companyFailingSince(), p.boardWorkMode(), p.boardLocation());
    }

    private static AnalyzedPosting posting(Facts facts, AnalysisStatus status) {
        return posting(facts, status, null);
    }

    private static AnalyzedPosting posting(Facts facts, AnalysisStatus status, WorkMode boardWorkMode) {
        return new AnalyzedPosting(1L, analysis(facts), status, "Backend Developer", "https://example.com/1", NOW,
                FIRST_SYNC, THIS_MORNING, "N26", FIRST_SYNC, THIS_MORNING, null, boardWorkMode, null);
    }

    private static Analysis analysis(Facts facts) {
        Analysis analysis = new Analysis(new JobPosting(mock(Company.class), "1",
                new PostingContent("Backend Developer", "Berlin", "<p>Text</p>", "https://example.com/1", NOW, null), NOW));
        analysis.update(facts, "claude-opus-5-6", NOW);
        return analysis;
    }

    private static Facts facts(Boolean developer, String... countries) {
        return new Facts(developer, List.of(countries), List.of(), null, null, List.of(), null, null, null, List.of(),
                Map.of());
    }
}
