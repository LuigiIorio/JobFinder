package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import io.github.luigiiorio.jobfinder.filter.Cities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Locations written as in the real postings. Allowed: where an EU citizen needs no visa. */
class LocationFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Berlin", "Berlin, Berlin, Germany", "MÜNCHEN", "Remote (Italy)", "Cork, Ireland", "Leuven (BE)", "Madrid HQ, ES",
            "Oslo, Norway", "Reykjavík", "Iceland", "Vaduz, Liechtenstein", "Zürich", "Geneva, Switzerland"})
    void placesWithNoVisaPass(String location) {
        assertThat(LocationFilter.matches(location, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "London", "London, UK", "Remote (UK)", "Cardiff, London or Remote (UK)", "Belfast, Northern Ireland",
            "Remote US", "US-Remote", "Remote (United States)", "Austin, TX", "New York City", "Ohio", "Toronto", "Remote, Brasil", "Bengaluru, India",
            "Singapore", "Belgrade, Serbia", "Kyiv, Ukraine", "Istanbul, Turkey", "Home Based - APAC"})
    void placesWhereAVisaIsNeededAreDropped(String location) {
        assertThat(LocationFilter.matches(location, null)).isFalse();
    }

    /** Sentences copied from the ads: the page hides the ones that name a place outside. */
    @Test
    void aWordInCapitalLettersIsNotAState() {
        assertThat(LocationFilter.namesOutsidePlace("A degree in Computer Science, OR 2+ years of experience, OR a boot camp")).isFalse();
        assertThat(List.of("Our office in Portland, OR", "Portland, OR 97201", "Portland, OR, or Berlin", "Work with us in the US")).allMatch(LocationFilter::namesOutsidePlace);
    }

    /** A city of the filters must never be left out of a page. */
    @Test
    void noCityOfTheFiltersIsOutside() {
        assertThat(Cities.all().values().stream().flatMap(List::stream)).noneMatch(LocationFilter::namesOutsidePlace).allMatch(Cities::contains);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "London or Berlin", "London; Paris", "Barcelona; Cardiff, London or Remote (UK)", "Toronto / Lisbon",
            // Dropped until 30 December 2026: the filter did not know the city
            "Manchester or Kosice", "Linköping; Elmira, New York; Bristol", "New York | Mannheim"})
    void oneAllowedPlaceIsEnough(String location) {
        assertThat(LocationFilter.matches(location, null)).isTrue();
    }

    /** The code of a Dutch or Italian province is often the one of an American state too. */
    @ParameterizedTest
    @ValueSource(strings = {"Amsterdam, NH", "Hilversum, NH", "Utrecht, UT", "Milano, MI", "Varese, VA"})
    void theCodeOfAProvinceIsNotAState(String location) {
        assertThat(LocationFilter.matches(location, null)).isTrue();
        assertThat(LocationFilter.namesOutsidePlace(location)).isFalse();
    }

    /** The analysis decides later on the full text. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Remote", "Remote - Europe", "Home based - EMEA", "Home based - Worldwide", "London; Remote", "N/A", "Multiple Locations",
            "Some Small Town"})
    void unclearPlacesPass(String location) {
        assertThat(LocationFilter.matches(location, null)).isTrue();
    }

    /** The code that Lever sends decides when the text alone does not tell. */
    @ParameterizedTest
    @CsvSource({
            "Remote, GB, false", "Alexandria, US, false", "Some Small Town, GB, false", "Remote, DE, true",
            "Some Small Town, IT, true", "Remote - Europe, US, true", "Worldwide, US, true", "LATAM, ES, false",
            // The code is only about the first place
            "London area; Barcelona, GB, true", "Kyiv; Some Small Town, UA, false", "Remote; Some Small Town, US, true"})
    void theCountryCodeDecidesWhenThePlaceIsUnclear(String location, String country, boolean passes) {
        assertThat(LocationFilter.matches(location, country)).isEqualTo(passes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dublin, Ohio", "Athens, GA", "Paris, Texas, United States", "Porto Alegre", "Jersey City, New Jersey",
            "Amsterdam, NY", "Vienna, VA", "Milan, MI", "Cartagena; Bogotá", "London or Birmingham", "London; Vancouver / Boston"})
    void placesWithAEuropeanNameElsewhereAreDropped(String location) {
        assertThat(LocationFilter.matches(location, null)).isFalse();
    }
}
