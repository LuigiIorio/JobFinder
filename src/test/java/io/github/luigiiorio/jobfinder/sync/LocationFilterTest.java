package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Locations written as in the real postings. Allowed: where an EU citizen needs no visa. */
class LocationFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Berlin", "Berlin, Berlin, Germany", "MÜNCHEN", "Remote (Italy)", "Cork, Ireland", "Leuven (BE)", "Madrid HQ, ES",
            "Oslo, Norway", "Reykjavík", "Iceland", "Vaduz, Liechtenstein", "Zürich", "Geneva, Switzerland"})
    void placesWithNoVisaPass(String location) {
        assertThat(LocationFilter.matches(location)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "London", "London, UK", "Remote (UK)", "Cardiff, London or Remote (UK)", "Belfast, Northern Ireland",
            "Remote US", "US-Remote", "Austin, TX", "New York City", "Ohio", "Toronto", "Remote, Brasil", "Bengaluru, India",
            "Singapore", "Belgrade, Serbia", "Kyiv, Ukraine", "Istanbul, Turkey", "Home Based - APAC"})
    void placesWhereAVisaIsNeededAreDropped(String location) {
        assertThat(LocationFilter.matches(location)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "London or Berlin", "London; Paris", "Barcelona; Cardiff, London or Remote (UK)", "Toronto / Lisbon"})
    void oneAllowedPlaceIsEnough(String location) {
        assertThat(LocationFilter.matches(location)).isTrue();
    }

    /** The analysis decides later on the full text. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Remote", "Remote - Europe", "Home based - EMEA", "Home based - Worldwide", "London; Remote", "N/A", "Multiple Locations",
            "Some Small Town"})
    void unclearPlacesPass(String location) {
        assertThat(LocationFilter.matches(location)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Dublin, Ohio", "Athens, GA", "Paris, Texas, United States", "Porto Alegre", "Jersey City, New Jersey"})
    void placesWithAEuropeanNameElsewhereAreDropped(String location) {
        assertThat(LocationFilter.matches(location)).isFalse();
    }
}
