package io.github.luigiiorio.jobfinder.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CitiesTest {

    @Test
    void aCityIsFoundInWhateverWayItIsWritten() {
        assertThat(List.of("Krakow", "Kraków", "KRAKÓW", " krakow ", "Cracow")).allSatisfy(city -> assertThat(Cities.inTheList(city)).isEqualTo("Krakow"));
        assertThat(Cities.inTheList("Dusseldorf")).isEqualTo("Düsseldorf");
        assertThat(Cities.inTheList("Łódź")).isEqualTo("Lodz");
        assertThat(Cities.inTheList("Malmö")).isEqualTo("Malmo");
        assertThat(Cities.inTheList("London")).isNull();
        assertThat(Cities.contains("Kraków")).isTrue();
        assertThat(Cities.contains("London")).isFalse();
    }

    @Test
    void everyCityOfTheListIsItselfAndHasItsCountry() {
        for (Map.Entry<String, List<String>> country : Cities.all().entrySet()) {
            assertThat(country.getValue()).allSatisfy(city -> {
                assertThat(Cities.inTheList(city)).isEqualTo(city);
                assertThat(Cities.countryOf(city)).isEqualTo(country.getKey());
            });
        }
        assertThat(Cities.countryOf("London")).isNull();
    }
}
