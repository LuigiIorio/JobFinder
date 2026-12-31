package io.github.luigiiorio.jobfinder.filter;

import static io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation.NOT_ONLY_RESIDENTS;
import static io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation.OPEN_TO_RELOCATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.analysis.AdCities;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Moving;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Question;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Where;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Which jobs each filter shows. One rule for all: who chooses something sees only the jobs that say it. */
class FilterSettingsTest {

    @Test
    void withoutChoicesEveryJobIsShown() {
        assertThat(passes(FilterSettings.NONE, place(null, List.of("DE")))).isTrue();
        assertThat(FilterSettings.NONE.inUse()).isFalse();
    }

    @Test
    void aCountryAlsoFindsTheJobsOpenToTheWholeEu() {
        FilterSettings filters = countries("DE", "FR");

        assertThat(passes(filters, place(null, List.of("IT", "DE")))).isTrue();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("EU")))).isTrue();
        assertThat(passes(filters, place(null, List.of("IT")))).isFalse();
    }

    @Test
    void aCityFindsItsNameAndTheRemoteJobsOfItsCountryOrOfTheEu() {
        FilterSettings filters = cities("Madrid", "Krakow");

        assertThat(passes(filters, place(WorkMode.ONSITE, List.of("ES"), "Barcelona", "Madrid"))).isTrue();
        assertThat(passes(filters, place(null, List.of("PL"), "Kraków"))).isTrue();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("ES")))).isTrue();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("ES"), "Barcelona"))).isTrue();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("NL", "EU"), "Amsterdam"))).isTrue();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("DE")))).isFalse();
        assertThat(passes(filters, place(WorkMode.HYBRID, List.of("ES"), "Barcelona"))).isFalse();
    }

    /** Three ads of 30 December 2026 were missing from the filter, because the analysis kept the name that the company wrote. */
    @ParameterizedTest
    @CsvSource({"Krakow, PL, Cracow", "Frankfurt, DE, Frankfurt am Main", "Hanover, DE, Hannover", "The Hague, NL, Den Haag", "Bucharest, RO, București"})
    void aCityAlsoFindsItsOtherNames(String chosen, String country, String named) {
        assertThat(passes(cities(chosen), place(WorkMode.ONSITE, List.of(country), named))).isTrue();
        assertThat(passes(cities("Paris"), place(WorkMode.ONSITE, List.of(country), named))).isFalse();
    }

    @Test
    void everyOtherNameIsOfACityThatCanBeChosen() {
        assertThat(Cities.OTHER_NAMES.values()).allSatisfy(city -> assertThat(cities(city).cities()).containsExactly(city));
    }

    /** Augsburg has the number 2954172 on GeoNames. The main cities keep their name, so the filters saved before still work. */
    @Test
    void everyCityCanBeChosenAndTheMainOnesKeepTheirName() {
        FilterSettings filters = cities("2954172", "2950159", "Berlin", "99999999999", "0", "-1", "Augsburg", "berlin");

        assertThat(filters.cities()).containsExactly("2954172", "Berlin");
        assertThat(filters.placesInWords()).isEqualTo("Augsburg, Berlin");
        assertThat(filters.citiesInFull()).containsExactly(Map.entry("2954172", "Augsburg, Germany"), Map.entry("Berlin", "Berlin, Germany"));
        assertThat(filters.asParameters()).containsEntry("cities", "2954172,Berlin");
        assertThat(filters.inTheWholeCountry()).isEqualTo(countries("DE"));
        assertThat(passes(filters, place(WorkMode.ONSITE, List.of("DE"), "Augsburg"))).isTrue();
        assertThat(passes(filters, place(WorkMode.ONSITE, List.of("DE"), "Berlin Kreuzberg"))).isTrue();
        assertThat(unanswered(filters, place(WorkMode.ONSITE, List.of("DE"), "Munich"))).isEmpty();
        assertThat(passes(filters, place(WorkMode.REMOTE, List.of("DE"), "Munich"))).isTrue();
    }

    @Test
    void theRegionIsThereOnlyIfTheNameIsNotEnough() {
        assertThat(cities("2954172").citiesInFull()).containsExactly(Map.entry("2954172", "Augsburg, Germany"));
        assertThat(cities("Berlin").citiesInFull()).containsExactly(Map.entry("Berlin", "Berlin, Germany"));
        assertThat(cities("2911522").citiesInFull()).containsExactly(Map.entry("2911522", "Halle, Saxony-Anhalt, Germany"));
    }

    @Test
    void theFiltersNeverGrowMoreThanWhatABrowserKeeps() {
        assertThat(cities(IntStream.range(2_800_000, 2_960_000).mapToObj(Integer::toString).toArray(String[]::new)).cities()).hasSize(200);
    }

    /** A wrong "no" hides the job from who looks for it: the ad goes with the ones that do not say the city. */
    @ParameterizedTest
    @CsvSource({"DE, Neustadt", "DE, Bavaria", "DE, Atlantisstadt", "IT, Puglia"})
    void aJobInAPlaceThatIsNotClearIsNotLost(String country, String place) {
        FilterSettings filters = cities("Berlin", "Milan");

        assertThat(unanswered(filters, place(WorkMode.ONSITE, List.of(country), place))).contains(Set.of(Question.CITY));
        assertThat(unanswered(cities("Paris"), place(WorkMode.ONSITE, List.of(country), place))).isEmpty();
    }

    @Test
    void ofManyCitiesOneIsEnough() {
        Analysis ad = place(WorkMode.ONSITE, List.of("DE", "IT"), "München", "Bozen", "Athens");

        assertThat(passes(cities("Munich"), ad)).isTrue();
        assertThat(passes(cities("3181913"), ad)).isTrue(); // Bolzano
        assertThat(passes(cities("Athens"), ad)).isTrue(); // the ad forgot Greece among its countries
        assertThat(unanswered(cities("Milan"), ad)).isEmpty();
    }

    /** "Spain", in an office: it could be Madrid, but the ad does not say it. */
    @Test
    void aJobThatNamesOnlyTheCountryIsNotInTheCity() {
        assertThat(passes(cities("Madrid"), place(WorkMode.HYBRID, List.of("ES")))).isFalse();
        assertThat(passes(cities("Madrid"), place(null, List.of("ES")))).isFalse();
        assertThat(passes(cities("Madrid"), place(null, List.of("EU")))).isFalse();
    }

    /** "San Francisco or Europe": the city that it names is not one of ours, so it does not say which one is. */
    @Test
    void aJobThatNamesOnlyACityOutsideDoesNotSayTheCity() {
        assertThat(unanswered(cities("Rotterdam"), place(null, List.of("US", "EU"), "San Francisco"))).contains(Set.of(Question.CITY));
        assertThat(unanswered(cities("Rotterdam"), place(null, List.of("US", "EU"), "San Francisco", "Amsterdam"))).isEmpty();
    }

    @Test
    void countriesAndCitiesAreNeverMixedAndWhatIsNotAmongTheChoicesIsLeftOut() {
        FilterSettings cities = new FilterSettings(Where.CITIES, List.of("DE"), List.of("Madrid", "Atlantis"), null, List.of("English", "Klingon"), null, null);
        assertThat(cities.countries()).isEmpty();
        assertThat(cities.cities()).containsExactly("Madrid");
        assertThat(cities.languages()).containsExactly("English");
        assertThat(new FilterSettings(Where.COUNTRIES, List.of("DE", "US"), List.of("Madrid"), null, null, null, null))
                .isEqualTo(countries("DE"));
    }

    @Test
    void theLevelAlwaysCounts() {
        FilterSettings filters = new FilterSettings(null, null, null, List.of(Seniority.JUNIOR, Seniority.MID), null, null, null);

        assertThat(passes(filters, experience(2, Seniority.MID))).isTrue();
        assertThat(passes(filters, experience(2, Seniority.SENIOR))).isFalse(); // whatever the years say
        assertThat(passes(filters, experience(null, null))).isFalse();
    }

    @Test
    void theUserMustSpeakAllTheLanguagesOfTheAd() {
        assertThat(passes(languages("English", "Italian"), asks("English"))).isTrue();
        assertThat(passes(languages("English", "Italian"), asks("English", "Polish"))).isFalse();
        assertThat(passes(languages("English"), asks())).isFalse(); // the ad does not say it
    }

    @Test
    void whereTheAdGivesAChoiceOneLanguageIsEnough() {
        Analysis choice = says("Fluent in English or German", "English", "German");
        Analysis both = says("Polish, and English or German", "Polish", "English", "German");

        assertThat(passes(languages("English"), choice)).isTrue();
        assertThat(passes(languages("English"), both)).isFalse();
        assertThat(passes(languages("Polish", "German"), both)).isTrue();
        assertThat(passes(languages("Polish"), choice)).isFalse();
        assertThat(passes(languages("Polish"), both)).isFalse();
    }

    @Test
    void theWorkMode() {
        FilterSettings filters = new FilterSettings(null, null, null, null, null, List.of(WorkMode.REMOTE, WorkMode.HYBRID), null);

        assertThat(passes(filters, place(WorkMode.HYBRID, List.of("DE")))).isTrue();
        assertThat(passes(filters, place(WorkMode.ONSITE, List.of("DE")))).isFalse();
        assertThat(passes(filters, place(null, List.of("DE")))).isFalse();
    }

    @Test
    void relocationWelcomeShowsOnlyTheAdsWithThatLabel() {
        FilterSettings filters = relocation(OPEN_TO_RELOCATION);

        assertThat(unanswered(filters, Moving.WELCOME)).contains(Set.of());
        assertThat(unanswered(filters, Moving.MUST_ALREADY_LIVE_THERE)).isEmpty();
        assertThat(unanswered(filters, (Moving) null)).contains(Set.of(Question.RELOCATION)); // counted in the line above the list
        for (Moving moving : new Moving[]{Moving.WELCOME, Moving.MUST_ALREADY_LIVE_THERE, null}) {
            assertThat(unanswered(FilterSettings.NONE, moving)).contains(Set.of());
        }
    }

    /** Until 30 December 2026 there was a second choice, that hid the jobs for people who already live there. */
    @Test
    void theOldChoiceOfTheRelocationMeansNothing() {
        assertThat(relocation(NOT_ONLY_RESIDENTS)).isEqualTo(FilterSettings.NONE);
        assertThat(relocation(NOT_ONLY_RESIDENTS).inUse()).isFalse();
        assertThat(relocation(NOT_ONLY_RESIDENTS, OPEN_TO_RELOCATION)).isEqualTo(relocation(OPEN_TO_RELOCATION));
        assertThat(relocation(OPEN_TO_RELOCATION).asParameters()).containsEntry("relocation", "OPEN_TO_RELOCATION");
    }

    /** The ad contradicts itself: nobody knows which answer is right, so nobody must miss the job. */
    @Test
    void anAdThatIsNotClearIsShownWithBothAnswers() {
        Analysis mode = notClear(Fact.WORK_MODE, side("REMOTE", "This is a fully remote role"), side("HYBRID", "3 days a week in Berlin"));
        assertThat(passes(workModes(WorkMode.REMOTE), mode)).isTrue();
        assertThat(passes(workModes(WorkMode.HYBRID), mode)).isTrue();
        assertThat(passes(workModes(WorkMode.ONSITE), mode)).isFalse();
        assertThat(passes(cities("Munich"), mode)).isTrue(); // it could be remote, in all Germany

        Analysis asks = notClear(Fact.LANGUAGES, side("English", "English is enough"),
                new Side(List.of("English", "German"), "Fluent German and English", false));
        assertThat(passes(languages("English"), asks)).isTrue();
        assertThat(passes(languages("English", "German"), asks)).isTrue();
        assertThat(passes(languages("French"), asks)).isFalse();
    }

    @Test
    void aJobWithTwoPossibleLevelsIsShownWithBoth() {
        Facts mid = experience(3, Seniority.MID).facts();
        Analysis midOrSenior = analysis(mid.withDoubts(Seniority.SENIOR, Map.of()));

        assertThat(passes(levels(Seniority.MID), midOrSenior)).isTrue();
        assertThat(passes(levels(Seniority.SENIOR), midOrSenior)).isTrue();
        assertThat(passes(levels(Seniority.JUNIOR), midOrSenior)).isFalse();
    }

    /** The page says how many jobs are left out only for this: a wrong answer is another thing. */
    @Test
    void whatTheAdDoesNotSayIsNotAWrongAnswer() {
        FilterSettings all = new FilterSettings(Where.CITIES, null, List.of("Berlin"), List.of(Seniority.JUNIOR), List.of("English"),
                List.of(WorkMode.REMOTE), List.of(OPEN_TO_RELOCATION));

        assertThat(unanswered(all, place(null, List.of("DE")))).contains(Set.of(Question.values()));
        assertThat(unanswered(all, place(WorkMode.HYBRID, List.of("DE")))).isEmpty(); // it says another work mode
        assertThat(unanswered(all, experience(1, Seniority.SENIOR))).isEmpty();
        assertThat(unanswered(cities("Berlin"), place(WorkMode.ONSITE, List.of("DE")))).contains(Set.of(Question.CITY));
        assertThat(unanswered(cities("Berlin"), place(WorkMode.ONSITE, List.of("DE"), "Munich"))).isEmpty();
        assertThat(unanswered(cities("Berlin"), place(WorkMode.ONSITE, List.of("ES")))).isEmpty();

        assertThat(Question.inWords(Set.of(Question.WORK_MODE))).isEqualTo("the work mode");
        assertThat(Question.inWords(Set.of(Question.WORK_MODE, Question.LEVEL, Question.CITY))).isEqualTo("the city, the level or the work mode");
    }

    @Test
    void theButtonsSayWhatIsChosenInAFewWords() {
        assertThat(FilterSettings.NONE.placesInWords()).isEqualTo("All countries");
        assertThat(countries("DE", "FR").placesInWords()).isEqualTo("Germany, France");
        assertThat(cities("Berlin", "Munich", "Madrid").placesInWords()).isEqualTo("Berlin +2");
        assertThat(FilterSettings.NONE.languagesInWords()).isEqualTo("Any");
        assertThat(languages("English").languagesInWords()).isEqualTo("English");
    }

    /** The jobs that come first and are counted in "2 in Metzingen, 306 remote": a doubt is shown, but it is not surely there. */
    @Test
    void theJobsOfACityAreTheOnesThatSurelyNameItAndAreNotOnlyRemote() {
        FilterSettings metzingen = cities("2871486");

        assertThat(metzingen.isInAChosenCity(AdCities.of(List.of("METZINGEN"), List.of("DE"), null), List.of())).isTrue();
        assertThat(metzingen.isInAChosenCity(AdCities.of(List.of("Metzingen"), List.of("DE"), null), List.of(WorkMode.REMOTE))).isFalse();
        assertThat(cities("3169522").isInAChosenCity(AdCities.of(List.of("Reggio"), List.of("IT"), null), List.of(WorkMode.ONSITE))).isFalse();
    }

    private static Optional<Set<Question>> unanswered(FilterSettings filters, Analysis analysis) {
        List<WorkMode> modes = analysis.getWorkMode() != null ? List.of(analysis.getWorkMode())
                : analysis.sidesOf(Fact.WORK_MODE).stream().map(side -> WorkMode.valueOf(side.says().getFirst())).toList();
        return filters.unanswered(analysis, AdCities.of(analysis.getCities(), analysis.getCountries(), null), modes, analysis.getLevels(), null);
    }

    private static Optional<Set<Question>> unanswered(FilterSettings filters, Moving moving) {
        return filters.unanswered(place(null, List.of("DE")), AdCities.of(List.of(), List.of("DE"), null), List.of(), List.of(), moving);
    }

    private static boolean passes(FilterSettings filters, Analysis analysis) {
        return unanswered(filters, analysis).equals(Optional.of(Set.of()));
    }

    private static FilterSettings countries(String... codes) {
        return new FilterSettings(Where.COUNTRIES, List.of(codes), null, null, null, null, null);
    }

    private static FilterSettings cities(String... cities) {
        return new FilterSettings(Where.CITIES, null, List.of(cities), null, null, null, null);
    }

    private static FilterSettings languages(String... languages) {
        return new FilterSettings(null, null, null, null, List.of(languages), null, null);
    }

    private static FilterSettings relocation(Relocation... chosen) {
        return new FilterSettings(null, null, null, null, null, null, List.of(chosen));
    }

    private static FilterSettings workModes(WorkMode... modes) {
        return new FilterSettings(null, null, null, null, null, List.of(modes), null);
    }

    private static FilterSettings levels(Seniority... levels) {
        return new FilterSettings(null, null, null, List.of(levels), null, null, null);
    }

    private static Side side(String says, String sentence) {
        return new Side(List.of(says), sentence, false);
    }

    private static Analysis notClear(Fact fact, Side... sides) {
        return analysis(place(null, List.of("DE"), "Berlin").facts().withDoubts(null, Map.of(fact, List.of(sides))));
    }

    private static Analysis place(WorkMode workMode, List<String> countries, String... cities) {
        return analysis(new Facts(true, countries, List.of(cities), null, null, List.of(), null, workMode, null, List.of(), Map.of()));
    }

    private static Analysis experience(Integer years, Seniority level) {
        return analysis(new Facts(true, List.of("DE"), List.of(), years, level, List.of(), null, null, null, List.of(), Map.of()));
    }

    private static Analysis asks(String... languages) {
        return analysis(new Facts(true, List.of("DE"), List.of(), null, null, List.of(languages), null, null, null, List.of(), Map.of()));
    }

    private static Analysis says(String sentence, String... languages) {
        return analysis(new Facts(true, List.of("DE"), List.of(), null, null, List.of(languages), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(Origin.Source.STATED, sentence))));
    }

    private static Analysis analysis(Facts facts) {
        Analysis analysis = new Analysis(mock(JobPosting.class));
        analysis.update(facts, "claude-opus-5-6", Instant.EPOCH);
        return analysis;
    }
}
