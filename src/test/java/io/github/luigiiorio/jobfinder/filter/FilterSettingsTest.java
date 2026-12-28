package io.github.luigiiorio.jobfinder.filter;

import static io.github.luigiiorio.jobfinder.filter.FilterMode.OFF;
import static io.github.luigiiorio.jobfinder.filter.FilterMode.STRICT;
import static io.github.luigiiorio.jobfinder.filter.FilterMode.WEAK;
import static io.github.luigiiorio.jobfinder.filter.FilterResult.Answer.NO;
import static io.github.luigiiorio.jobfinder.filter.FilterResult.Answer.NOT_USED;
import static io.github.luigiiorio.jobfinder.filter.FilterResult.Answer.UNKNOWN;
import static io.github.luigiiorio.jobfinder.filter.FilterResult.Answer.YES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What each filter says about a posting. */
class FilterSettingsTest {

    private final FilterSettings filters = new FilterSettings();

    @Test
    void withoutChoicesNothingIsHidden() {
        assertThat(check(silent())).hasSize(FilterName.values().length)
                .allMatch(result -> result.answer() == NOT_USED && result.passes());
    }

    @Test
    void aCountryAlsoFindsTheJobsOpenToTheWholeEu() {
        filters.searchCountries(List.of("DE", "FR"));

        assertThat(location(null, List.of("IT", "DE"))).isEqualTo(YES);
        assertThat(location(WorkMode.REMOTE, List.of("EU"))).isEqualTo(YES);
        assertThat(location(null, List.of("IT"))).isEqualTo(NO);
    }

    @Test
    void aCityFindsItsNameAndTheRemoteJobsOfItsCountryOrOfTheEu() {
        filters.searchCities(List.of("Madrid", "Krakow"), STRICT);

        assertThat(location(WorkMode.ONSITE, List.of("ES"), "Barcelona", "Madrid")).isEqualTo(YES);
        assertThat(location(null, List.of("PL"), "Kraków")).isEqualTo(YES);
        assertThat(location(WorkMode.REMOTE, List.of("ES"))).isEqualTo(YES);
        assertThat(location(WorkMode.REMOTE, List.of("ES"), "Barcelona")).isEqualTo(YES);
        assertThat(location(WorkMode.REMOTE, List.of("NL", "EU"), "Amsterdam")).isEqualTo(YES);
        assertThat(location(WorkMode.REMOTE, List.of("DE"))).isEqualTo(NO);
        assertThat(location(WorkMode.HYBRID, List.of("ES"), "Barcelona")).isEqualTo(NO);
        assertThat(location(null, List.of("DE"))).isEqualTo(NO);
    }

    @Test
    void aJobThatIsNotRemoteAndNamesOnlyTheCountryDependsOnTheMode() {
        filters.searchCities(List.of("Madrid"), STRICT);
        assertThat(location(WorkMode.HYBRID, List.of("ES"))).isEqualTo(UNKNOWN);
        assertThat(location(null, List.of("ES"))).isEqualTo(UNKNOWN);
        assertThat(location(null, List.of("EU"))).isEqualTo(UNKNOWN);
        assertThat(result(FilterName.LOCATION, place(null, List.of("ES"))).passes()).isFalse();

        filters.searchCities(List.of("Madrid"), WEAK);
        assertThat(result(FilterName.LOCATION, place(null, List.of("ES"))).passes()).isTrue();
    }

    @Test
    void countriesAndCitiesAreNeverMixed() {
        filters.searchCities(List.of("Madrid"), WEAK);
        filters.searchCountries(List.of("DE"));
        assertThat(filters.getCities()).isEmpty();

        filters.searchCities(List.of("Madrid"), WEAK);
        assertThat(filters.getCountries()).isEmpty();
        assertThatThrownBy(() -> filters.searchCities(List.of("Madrid"), OFF)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"2, 4, 1, NO", "2, 4, 2, YES", "2, 4, 4, YES", "2, 4, 5, NO", ", 3, 0, YES", ", 3, 4, NO", "3, , 9, YES",
            "3, , 2, NO", ", 3, , UNKNOWN", ", , 9, NOT_USED"})
    void theYearsAreARange(Integer min, Integer max, Integer asked, Answer expected) {
        filters.filterYears(min, max, STRICT);

        assertThat(result(FilterName.YEARS, experience(asked, null)).answer()).isEqualTo(expected);
    }

    @Test
    void theMinimumCannotBeMoreThanTheMaximum() {
        assertThatThrownBy(() -> filters.filterYears(5, 3, WEAK)).isInstanceOf(IllegalArgumentException.class);
    }

    /** The years are a fact, the level is an estimate. */
    @Test
    void withAFilterOnTheYearsTheLevelCountsOnlyForTheAdsThatDoNotSayThem() {
        filters.filterYears(null, 3, WEAK);
        filters.filterLevels(List.of(Seniority.JUNIOR, Seniority.MID));

        assertThat(check(experience(2, Seniority.SENIOR))).allMatch(FilterResult::passes);
        assertThat(result(FilterName.LEVEL, experience(2, Seniority.SENIOR)).answer()).isEqualTo(NOT_USED);
        assertThat(result(FilterName.LEVEL, experience(null, Seniority.SENIOR)).answer()).isEqualTo(NO);
        assertThat(result(FilterName.LEVEL, experience(null, Seniority.MID)).answer()).isEqualTo(YES);
    }

    @Test
    void anAdWithoutALevelIsShown() {
        filters.filterLevels(List.of(Seniority.JUNIOR));

        assertThat(result(FilterName.LEVEL, experience(null, null)).answer()).isEqualTo(UNKNOWN);
        assertThat(result(FilterName.LEVEL, experience(null, null)).passes()).isTrue();
    }

    @Test
    void withNoLevelChosenTheFilterIsOff() {
        assertThat(result(FilterName.LEVEL, experience(null, Seniority.SENIOR)).answer()).isEqualTo(NOT_USED);
    }

    @Test
    void withoutAFilterOnTheYearsTheLevelCountsForAllTheAds() {
        filters.filterLevels(List.of(Seniority.JUNIOR));
        assertThat(result(FilterName.LEVEL, experience(8, Seniority.SENIOR)).answer()).isEqualTo(NO); // no years chosen

        filters.filterYears(null, 3, OFF);
        assertThat(result(FilterName.LEVEL, experience(8, Seniority.SENIOR)).answer()).isEqualTo(NO);
        assertThat(result(FilterName.LEVEL, experience(2, Seniority.JUNIOR)).answer()).isEqualTo(YES);
    }

    @Test
    void theUserMustSpeakAllTheLanguagesOfTheAd() {
        filters.filterLanguages(List.of("English", "Italian"));

        assertThat(result(FilterName.LANGUAGES, languages("English")).answer()).isEqualTo(YES);
        assertThat(result(FilterName.LANGUAGES, languages("English", "Polish")).answer()).isEqualTo(NO);
    }

    @Test
    void withNoLanguagesChosenTheFilterIsOff() {
        assertThat(result(FilterName.LANGUAGES, languages("Polish")).answer()).isEqualTo(NOT_USED);
        assertThat(result(FilterName.LANGUAGES, languages("Polish")).passes()).isTrue();
    }

    @Test
    void anAdWithoutALanguageIsShown() {
        filters.filterLanguages(List.of("English"));

        assertThat(result(FilterName.LANGUAGES, languages()).answer()).isEqualTo(UNKNOWN);
        assertThat(result(FilterName.LANGUAGES, languages()).passes()).isTrue();
    }

    @Test
    void anAdThatAlsoAsksForGermanIsHiddenToWhoSpeaksOnlyEnglish() {
        filters.filterLanguages(List.of("English"));
        assertThat(result(FilterName.LANGUAGES, languages("German", "English")).passes()).isFalse();
    }

    @Test
    void whereTheAdGivesAChoiceOneLanguageIsEnough() {
        Analysis choice = says(Origin.Source.STATED, "Fluent in English or German", "English", "German");
        Analysis both = says(Origin.Source.STATED, "Polish, and English or German", "Polish", "English", "German");
        filters.filterLanguages(List.of("English"));
        assertThat(result(FilterName.LANGUAGES, choice).answer()).isEqualTo(YES);
        assertThat(result(FilterName.LANGUAGES, both).answer()).isEqualTo(NO);

        filters.filterLanguages(List.of("Polish", "German"));
        assertThat(result(FilterName.LANGUAGES, both).answer()).isEqualTo(YES);
        filters.filterLanguages(List.of("Polish"));
        assertThat(result(FilterName.LANGUAGES, choice).answer()).isEqualTo(NO);
        assertThat(result(FilterName.LANGUAGES, both).answer()).isEqualTo(NO);
    }

    @Test
    void anInferredLanguageCountsLikeAStatedOne() {
        filters.filterLanguages(List.of("English"));

        assertThat(result(FilterName.LANGUAGES, says(Origin.Source.INFERRED, "The ad is written in English.", "English")).passes()).isTrue();
    }

    private static Analysis says(Origin.Source source, String evidence, String... languages) {
        Analysis analysis = new Analysis(mock(JobPosting.class));
        analysis.update(new Facts(true, List.of("DE"), List.of(), null, null, List.of(languages), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(source, evidence))), "claude-opus-5-6", Instant.EPOCH);
        return analysis;
    }

    @Test
    void relocationRejectsTheAdsThatAskToLiveThereAlready() {
        assertThat(result(FilterName.RELOCATION, residence(true)).passes()).isTrue(); // off at the start

        filters.filterRelocation(WEAK);
        assertThat(result(FilterName.RELOCATION, residence(true)).answer()).isEqualTo(NO);
        assertThat(result(FilterName.RELOCATION, residence(false)).answer()).isEqualTo(YES);
        assertThat(result(FilterName.RELOCATION, residence(null)).passes()).isTrue();

        filters.filterRelocation(STRICT);
        assertThat(result(FilterName.RELOCATION, residence(null)).passes()).isFalse();
    }

    private Answer location(WorkMode workMode, List<String> countries, String... cities) {
        return result(FilterName.LOCATION, place(workMode, countries, cities)).answer();
    }

    private FilterResult result(FilterName filter, Analysis analysis) {
        return check(analysis).get(filter.ordinal());
    }

    private List<FilterResult> check(Analysis analysis) {
        return filters.check(analysis, analysis.getWorkMode());
    }

    private static Analysis silent() {
        return place(null, List.of("DE"));
    }

    private static Analysis place(WorkMode workMode, List<String> countries, String... cities) {
        return analysis(countries, List.of(cities), null, null, List.of(), null, workMode);
    }

    private static Analysis experience(Integer years, Seniority level) {
        return analysis(List.of("DE"), List.of(), years, level, List.of(), null, null);
    }

    private static Analysis languages(String... languages) {
        return analysis(List.of("DE"), List.of(), null, null, List.of(languages), null, null);
    }

    private static Analysis residence(Boolean required) {
        return analysis(List.of("DE"), List.of(), null, null, List.of(), required, null);
    }

    private static Analysis analysis(List<String> countries, List<String> cities, Integer years, Seniority level,
                                     List<String> languages, Boolean residence, WorkMode workMode) {
        Analysis analysis = new Analysis(mock(JobPosting.class));
        analysis.update(new Facts(true, countries, cities, years, level, languages, residence, workMode, null, List.of(),
                Map.of()), "claude-opus-5-6", Instant.EPOCH);
        return analysis;
    }
}
