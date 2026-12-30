package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.city.City;
import org.junit.jupiter.api.Test;

class AdCitiesTest {

    @Test
    void moreCitiesInOneNameAreAllThere() {
        for (String name : List.of("Berlin/Munich", "Berlin or Munich", "Berlin; Munich", "Berlin & Munich", "Berlin und München", "Berlin, Munich")) {
            assertThat(names(name, "DE")).as(name).containsExactlyInAnyOrder("Berlin", "Munich");
        }
        assertThat(names("Metzingen / Riederich", "DE")).containsExactlyInAnyOrder("Metzingen", "Riederich");
        assertThat(names("Milano e Torino", "IT")).containsExactlyInAnyOrder("Milan", "Turin");
        assertThat(names("Bolzano/Bozen", "IT")).containsExactly("Bolzano");
    }

    /** One of the two can be the right one, so the job is not left out of the other cities. */
    @Test
    void ifOneOfThemIsNotKnownThereIsADoubt() {
        assertThat(AdCities.of(List.of("Berlin", "Atlantis"), List.of("DE"), null).inDoubt()).isTrue();
        assertThat(AdCities.of(List.of("Berlin"), List.of("DE"), null).inDoubt()).isFalse();
    }

    @Test
    void aCityOutsideIsNotThere() {
        assertThat(AdCities.of(List.of("London", "New York"), List.of("DE", "GB", "US"), null)).isEqualTo(new AdCities(Set.of(), false));
        assertThat(names("Monaco di Baviera", "DE")).containsExactly("Munich"); // Monaco is also a country
    }

    /** The company wrote the city and forgot its country. A small town could be another one. */
    @Test
    void aLargeCityOfAnotherCountryIsThere() {
        assertThat(names("Athens", "DE")).containsExactly("Athens");
        assertThat(names("Metzingen", "IT")).isEmpty();
        assertThat(List.of("Remote/Hybrid/On-site", "ganz", "BER", "All", "Braiins")).allSatisfy(name -> assertThat(names(name, "DE")).as(name).isEmpty());
    }

    private static List<String> names(String name, String country) {
        return AdCities.of(List.of(name), List.of(country), null).cities().stream().map(City::name).toList();
    }
}
