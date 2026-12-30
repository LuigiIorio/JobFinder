package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Moving;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.ProgrammingLanguage;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Where;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.results.AdFact.SideInWords;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import io.github.luigiiorio.jobfinder.results.ResultsPage.InTheCity;
import org.junit.jupiter.api.Test;

/** Which postings are shown, and what their cards say. */
class ResultsServiceTest {

    /** 09:00 in Berlin: the sync of 07:00 has surely finished. */
    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");
    private static final Instant THIS_MORNING = Instant.parse("2026-12-10T06:03:00Z");
    private static final Instant FIRST_SYNC = Instant.parse("2026-11-01T18:03:00Z");
    private static final Instant LAST_EVENING = Instant.parse("2026-12-09T18:03:00Z");

    private final AnalysisRepository repository = mock(AnalysisRepository.class);
    private FilterSettings filters = FilterSettings.NONE;
    private final ResultsService service = new ResultsService(repository,
            new SyncSchedule(List.of("07:00", "19:00"), "Europe/Berlin"), "Europe/Berlin", Duration.ZERO);

    @Test
    void theCardSaysTheFactsInWords() {
        Facts facts = new Facts(true, List.of("FR", "DE"), List.of("Paris", "Berlin"), 2, Seniority.JUNIOR,
                List.of("English", "French"), false, WorkMode.HYBRID, ContractType.FIXED_TERM, List.of("Java"),
                Map.of(Fact.RESIDENCE, new Origin(Origin.Source.STATED, "We help you to move here")));

        JobCard card = onlyCard(posting(facts, AnalysisStatus.DONE));

        assertThat(card).isEqualTo(new JobCard(1L, "Backend Developer", "N26", "https://example.com/1", "10 Dec 2026", new Age("Today", "Published 10 Dec 2026"),
                new Freshness("Checked today", false), false, "Paris, Berlin (France, Germany)", null, "2+ years", "Junior", null,
                "English, French", "Hybrid", "Relocation welcome", "Fixed term", List.of()));
        assertThat(card.getInShort()).containsExactly("Junior", "2+ years", "English, French", "Hybrid");
    }

    /** An ad with London, Montreal, Singapore and Warsaw: only Warsaw is for who needs no visa. */
    @Test
    void onlyTheAllowedPlacesAreShown() {
        assertThat(place(List.of("GB", "CA", "SG", "PL"), "London", "Montreal", "Singapore", "Warsaw")).isEqualTo("Warsaw (Poland)");
        assertThat(place(List.of("NL", "GB", "EU"), "Amsterdam", "London")).isEqualTo("Amsterdam (Netherlands) or anywhere in the EU");
        assertThat(place(List.of("US", "EU"), "New York City")).isEqualTo("anywhere in the EU");
        assertThat(place(List.of("DE"), "Berlin", "London")).isEqualTo("Berlin (Germany)");
        // A town that nobody knows: with only allowed countries it is surely there, otherwise it could be anywhere
        assertThat(place(List.of("DE"), "Atlantisdorf")).isEqualTo("Atlantisdorf (Germany)");
        assertThat(place(List.of("DE", "GB"), "Atlantisdorf")).isEqualTo("Germany");
        assertThat(place(List.of("DE"), "Parsdorf")).isEqualTo("Parsdorf (Germany)");
        assertThat(place(List.of("DE", "GB"), "Parsdorf", "Slough")).isEqualTo("Parsdorf (Germany)");
        assertThat(place(List.of("GB"), "London")).isEqualTo("outside the countries of JobFinder");
    }

    /** The names are in English, also where the ad has another one. A part of a city says more than the city. */
    @Test
    void theCitiesAreShownInEnglish() {
        assertThat(place(List.of("PL", "DE"), "Cracow", "Kraków", "München")).isEqualTo("Krakow, Munich (Poland, Germany)");
        assertThat(place(List.of("DE"), "Metzingen", "Kreuzberg")).isEqualTo("Metzingen, Kreuzberg (Germany)");
    }

    /** Some ads name twenty countries of the EU after "anywhere in the EU". The ones outside it say something more: they stay. */
    @Test
    void anywhereInTheEuStandsForItsCountries() {
        assertThat(place(List.of("EU", "LV", "SK", "MT", "ES"))).isEqualTo("anywhere in the EU");
        assertThat(place(List.of("NL", "CH", "DE", "EU", "NO"))).isEqualTo("anywhere in the EU, Switzerland, Norway");
        assertThat(place(List.of("DE", "CH", "EU"), "Berlin", "Zurich")).isEqualTo("Berlin, Zurich (Germany, Switzerland) or anywhere in the EU");
        assertThat(place(List.of("EU"), "Paris", "Berlin")).isEqualTo("Paris, Berlin or anywhere in the EU");
        // Only the countries of the cities: this ad names twenty-eight
        assertThat(place(List.of("FR", "IT", "NO", "PT", "HU", "EU"), "Paris")).isEqualTo("Paris (France) or anywhere in the EU, Norway");
        assertThat(place(List.of("DE", "EU"), "Atlantisdorf")).isEqualTo("Atlantisdorf (Germany) or anywhere in the EU"); // not in our list of cities
        assertThat(place(List.of("DE", "FR", "EU"), "Atlantisdorf")).isEqualTo("Atlantisdorf or anywhere in the EU");
        assertThat(place(List.of("DE", "FR", "EU"), "Parsdorf")).isEqualTo("Parsdorf (Germany) or anywhere in the EU");
        assertThat(place(List.of("NL", "CH", "DE"))).isEqualTo("Netherlands, Switzerland, Germany"); // without it all of them count
    }

    @Test
    void aSentenceThatNamesAPlaceWhereAVisaIsNeededIsNotShown() {
        Facts facts = new Facts(true, List.of("PL", "GB"), List.of(), null, null, List.of(), true, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(Origin.Source.STATED, "You must live in the United Kingdom or Poland")));

        assertThat(AdFact.of("Relocation", "Must already live there", facts, Fact.RESIDENCE))
                .isEqualTo(new AdFact("Relocation", "Must already live there", null, null, List.of()));
        assertThat(Words.leavesOutPlaces(analysis(facts))).isTrue();
        assertThat(Words.leavesOutPlaces(analysis(facts(true, "PL")))).isFalse();
    }

    @Test
    void aFactSaysTheSentenceItComesFromOrThatItIsEstimated() {
        Facts facts = new Facts(true, List.of("PL"), List.of(), 3, Seniority.SENIOR, List.of(), null, null, null, List.of(),
                Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, "3+ years with Java"), Fact.SENIORITY, new Origin(Origin.Source.INFERRED, "Leads the team.")));

        assertThat(AdFact.of("Years", "3+ years", facts, Fact.MIN_YEARS)).isEqualTo(new AdFact("Years", "3+ years", "3+ years with Java", null, List.of()));
        assertThat(AdFact.of("Level", "Senior", facts, Fact.SENIORITY)).isEqualTo(new AdFact("Level", "Senior", null, "Estimated by AI: Leads the team.", List.of()));
        assertThat(AdFact.of("Contract", null, facts, Fact.CONTRACT_TYPE)).isEqualTo(new AdFact("Contract", null, null, null, List.of()));
    }

    @Test
    void anAdThatContradictsItselfShowsWhatItSaysOnEachSide() {
        Side page = new Side(List.of("HYBRID"), "Hybrid", true);
        Side text = new Side(List.of("REMOTE"), "This is a fully remote role", false);
        Side abroad = new Side(List.of("ONSITE"), "In our office in London", false);

        assertThat(AdFact.notClear("Work mode", Fact.WORK_MODE, List.of(page, text, abroad))).isEqualTo(new AdFact("Work mode",
                "The ad is not clear", null, null, List.of(new SideInWords("The job page says", "hybrid", null),
                new SideInWords("The text says", "remote", "This is a fully remote role"),
                new SideInWords("The text also says", "office", null)))); // a place where a visa is needed is never shown
        assertThat(AdFact.notClear("Languages", Fact.LANGUAGES, List.of(new Side(List.of("English"), "English is enough", false))).sides())
                .containsExactly(new SideInWords("The text says", null, "English is enough"));
        assertThat(AdFact.notClear("Languages", Fact.LANGUAGES, List.of(new Side(List.of("English", "German"), "You speak both with our London team", false))).sides())
                .containsExactly(new SideInWords("The text says", "English, German", null));
    }

    @Test
    void theProgrammingLanguagesSayWhenOneIsEnough() {
        assertThat(Words.programmingLanguages(List.of())).isNull();
        assertThat(Words.programmingLanguages(List.of(new ProgrammingLanguage("Java", 3, false)))).isEqualTo("Java, 3+ years");
        assertThat(Words.programmingLanguages(List.of(new ProgrammingLanguage("Java", null, true), new ProgrammingLanguage("Kotlin", null, true))))
                .isEqualTo("Java or Kotlin");
        assertThat(Words.programmingLanguages(List.of(new ProgrammingLanguage("Go", null, true), new ProgrammingLanguage("Python", 3, false),
                new ProgrammingLanguage("Rust", null, true)))).isEqualTo("Python (3+ years), and Go or Rust");
    }

    private static String place(List<String> countries, String... cities) {
        return Words.place(analysis(new Facts(true, countries, List.of(cities), null, null, List.of(), null, null, null, List.of(), Map.of())));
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

        ResultsPage page = service.page(NOW, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of());

        assertThat(page.cards()).extracting(job -> job.card().place()).containsExactly("Italy");
    }

    @Test
    void theWorkModeOfTheBoardCountsOnlyWhenTheTextDoesNotSayIt() {
        Facts silent = new Facts(true, List.of("ES"), List.of("Barcelona"), null, null, List.of(), null, null, null, List.of(), Map.of());
        Facts hybrid = new Facts(true, List.of("ES"), List.of("Barcelona"), null, null, List.of(), null, WorkMode.HYBRID, null,
                List.of(), Map.of());

        assertThat(onlyCard(posting(silent, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Remote");
        assertThat(onlyCard(posting(hybrid, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Hybrid");

        // The same for the filter: a job in Barcelona is good for Madrid only if it is remote
        filters = new FilterSettings(Where.CITIES, null, List.of("Madrid"), null, null, null, null);
        assertThat(onlyCard(posting(silent, AnalysisStatus.DONE, WorkMode.REMOTE)).workMode()).isEqualTo("Remote");
        postings(posting(silent, AnalysisStatus.DONE), posting(silent, AnalysisStatus.DONE, WorkMode.ONSITE),
                posting(hybrid, AnalysisStatus.DONE, WorkMode.REMOTE));
        assertThat(service.page(NOW, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).cards()).isEmpty();
    }

    /**
     * In a small city two jobs are there and hundreds are remote: the two come first, and the numbers say it. After them the remote ones that
     * name the city: in Bologna they are the only ones.
     */
    @Test
    void theJobsInTheCityComeBeforeTheRemoteOnes() {
        postings(inMalaga("There, old", 9, WorkMode.ONSITE), inMalaga("There, new", 5, WorkMode.HYBRID), inMalaga("There, not said", 7, null),
                inMalaga("Remote, of a company there", 2, WorkMode.REMOTE), remote("Remote, today", 0), remote("Remote, old", 20));

        filters = new FilterSettings(Where.CITIES, null, List.of("Malaga"), null, null, null, null);
        assertThat(titles(null)).containsExactly("There, new", "There, not said", "There, old", "Remote, of a company there", "Remote, today", "Remote, old");
        assertThat(inTheCity()).isEqualTo(new InTheCity("Malaga", 3, 3));

        filters = new FilterSettings(Where.CITIES, null, List.of("Malaga", "Madrid"), null, null, null, null);
        assertThat(inTheCity()).isEqualTo(new InTheCity("these cities", 3, 3));
        filters = new FilterSettings(Where.CITIES, null, List.of("Seville"), null, null, null, null);
        assertThat(inTheCity()).isEqualTo(new InTheCity("Seville", 0, 3));
    }

    /** Metzingen is not one of the main cities: the filters have its number. */
    @Test
    void aCityOfTheSearchComesFirstToo() {
        postings(remote("Remote, today", 0), posting("Remote, of a company there", 5, WorkMode.REMOTE, List.of("DE"), "METZINGEN"),
                posting("There", 9, WorkMode.ONSITE, List.of("DE"), "Metzingen, Baden-Württemberg"));

        filters = new FilterSettings(Where.CITIES, null, List.of("2871486"), null, null, null, null);
        assertThat(titles(null)).containsExactly("There", "Remote, of a company there", "Remote, today");
        assertThat(inTheCity()).isEqualTo(new InTheCity("Metzingen", 1, 2));
    }

    @Test
    void theNumbersOfTheCityAreThereOnlyIfTheySayMore() {
        postings(inMalaga("There", 9, WorkMode.ONSITE), remote("Remote", 0));

        filters = new FilterSettings(Where.CITIES, null, List.of("Malaga"), null, null, List.of(WorkMode.HYBRID, WorkMode.ONSITE), null);
        assertThat(inTheCity()).isNull();
        filters = new FilterSettings(Where.CITIES, null, List.of("Malaga"), null, null, List.of(WorkMode.REMOTE), null);
        assertThat(inTheCity()).isNull();
        filters = new FilterSettings(Where.COUNTRIES, List.of("ES"), null, null, null, null, null);
        assertThat(inTheCity()).isNull();
        assertThat(titles(null)).containsExactly("Remote", "There"); // without a city only the date counts
    }

    private InTheCity inTheCity() {
        return service.page(NOW, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).inTheCity();
    }

    private static AnalyzedPosting inMalaga(String title, int daysAgo, WorkMode workMode) {
        return posting(title, daysAgo, workMode, List.of("ES"), "Malaga");
    }

    private static AnalyzedPosting remote(String title, int daysAgo) {
        return posting(title, daysAgo, WorkMode.REMOTE, List.of("EU"));
    }

    private static AnalyzedPosting posting(String title, int daysAgo, WorkMode workMode, List<String> countries, String... cities) {
        Facts facts = new Facts(true, countries, List.of(cities), null, null, List.of(), null, workMode, null, List.of(), Map.of());
        Company company = mock(Company.class);
        when(company.getName()).thenReturn("N26");
        when(company.getLastSyncedAt()).thenReturn(THIS_MORNING);
        Analysis analysis = new Analysis(MadeUpAd.of(1, title, NOW.minus(Duration.ofDays(daysAgo))).posting(company));
        analysis.update(facts, "claude-opus-5-6", NOW);
        return AnalyzedPosting.of(analysis);
    }

    /** New means published recently. An old ad that a company uses again is not new, also if the app found it today. */
    @Test
    void canShowOnlyTheNewJobs() {
        postings(
                posting("Yesterday", NOW.minusSeconds(24 * 3600)),
                posting("A bit before", NOW.minusSeconds(24 * 3600 + 1)),
                posting("Years ago", Instant.parse("2019-05-01T10:00:00Z")),
                posting("Now", NOW));

        assertThat(titles(1)).containsExactly("Now", "Yesterday");
        assertThat(titles(7)).containsExactly("Now", "Yesterday", "A bit before");
        assertThat(titles(null)).containsExactly("Now", "Yesterday", "A bit before", "Years ago");
        assertThat(service.page(NOW, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).cards().getLast().card().age())
                .isEqualTo(new Age("7 years ago", "Published 1 May 2019"));
    }

    @Test
    void anAdThatOnlyCollectsCvsIsNotShown() {
        postings(posting("Join our Software Engineer Talent Network", NOW), posting("Software Engineer, Network", NOW));

        assertThat(titles(null)).containsExactly("Software Engineer, Network");
    }

    private List<String> titles(Integer days) {
        return service.page(NOW, new ListAddress(days, null, false, null), filters, Marks.NONE, null, List.of()).cards().stream().map(job -> job.card().title()).toList();
    }

    private static AnalyzedPosting posting(String title, Instant publishedAt) {
        return new AnalyzedPosting(1L, analysis(facts(true, "IT")), AnalysisStatus.DONE, title, "https://example.com/1",
                publishedAt, THIS_MORNING, 1L, "N26", THIS_MORNING, null, null, null, (Moving) null);
    }

    @Test
    void aChangedPostingStaysVisibleWithAWarning() {
        assertThat(onlyCard(posting(facts(true, "IT"), AnalysisStatus.WAITING)).textChanged()).isTrue();
        assertThat(onlyCard(posting(facts(true, "IT"), AnalysisStatus.DONE)).textChanged()).isFalse();
    }

    @Test
    void updatedTodayIsSaidOnlyIfItIsTrue() {
        postings(posting(facts(true, "IT"), AnalysisStatus.DONE));
        assertThat(updatedToday(NOW)).isTrue();
        assertThat(updatedToday(NOW.plus(Duration.ofDays(1)))).isFalse();
        postings();
        assertThat(updatedToday(NOW)).isFalse();
    }

    private boolean updatedToday(Instant now) {
        return service.page(now, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).updatedToday();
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
        // Checked this morning, and not this evening: today it was still there
        assertThat(freshness(THIS_MORNING, Instant.parse("2026-12-10T18:00:00Z"), Instant.parse("2026-12-10T20:00:00Z"))).isEqualTo(new Freshness("Checked today", false));
        // Before 07:00 nothing is late, and just after it the sync is still running
        assertThat(freshness(LAST_EVENING, null, Instant.parse("2026-12-10T05:00:00Z")).late()).isFalse();
        assertThat(freshness(LAST_EVENING, null, Instant.parse("2026-12-10T06:05:00Z")).late()).isFalse();
        assertThat(freshness(LAST_EVENING, THIS_MORNING, Instant.parse("2026-12-10T06:05:00Z")).late()).isTrue();
    }

    private Freshness freshness(Instant syncedAt, Instant failingSince, Instant now) {
        postings(new AnalyzedPosting(1L, analysis(facts(true, "IT")), AnalysisStatus.DONE, "Backend Developer",
                "https://example.com/1", NOW, syncedAt, 1L, "N26", syncedAt, failingSince, null, null, (Moving) null));
        return service.page(now, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).cards().getFirst().card().freshness();
    }

    private JobCard onlyCard(AnalyzedPosting posting) {
        postings(posting);
        List<JobGroup> cards = service.page(NOW, new ListAddress(null, null, false, null), filters, Marks.NONE, null, List.of()).cards();
        assertThat(cards).hasSize(1);
        return cards.getFirst().card();
    }

    /** Different jobs, also when the test gives them the same title: the same job in many places is in SameJobTest. */
    private void postings(AnalyzedPosting... postings) {
        when(repository.version()).thenAnswer(call -> UUID.randomUUID().toString());
        when(repository.findOpenPostings()).thenReturn(IntStream.range(0, postings.length).mapToObj(i -> i == 0 ? postings[i]
                : withTitle(postings[i], postings[i].title().equals("Backend Developer") ? "Backend Developer " + i : postings[i].title())).toList());
    }

    private static AnalyzedPosting withTitle(AnalyzedPosting p, String title) {
        return new AnalyzedPosting(p.id(), p.analysis(), p.status(), title, p.url(), p.publishedAt(), p.lastSeenAt(), p.companyId(), p.company(),
                p.companySyncedAt(), p.companyFailingSince(), p.boardWorkMode(), p.boardLocation(), p.moving());
    }

    private static AnalyzedPosting posting(Facts facts, AnalysisStatus status) {
        return posting(facts, status, null);
    }

    private static AnalyzedPosting posting(Facts facts, AnalysisStatus status, WorkMode boardWorkMode) {
        return new AnalyzedPosting(1L, analysis(facts), status, "Backend Developer", "https://example.com/1", NOW,
                THIS_MORNING, 1L, "N26", THIS_MORNING, null, boardWorkMode, null, facts.origins().get(Fact.RESIDENCE));
    }

    private static Analysis analysis(Facts facts) {
        Analysis analysis = new Analysis(MadeUpAd.of(1, "Backend Developer", NOW).posting(mock(Company.class)));
        analysis.update(facts, "claude-opus-5-6", NOW);
        return analysis;
    }

    private static Facts facts(Boolean developer, String... countries) {
        return new Facts(developer, List.of(countries), List.of(), null, null, List.of(), null, null, null, List.of(),
                Map.of());
    }
}
