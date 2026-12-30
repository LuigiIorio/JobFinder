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

    /** Before, one of them was lost without a word, and the job was hidden from who looks there. */
    @Test
    void noneOfTheCitiesIsLost() {
        assertThat(names("Berlin, Munich or Hamburg", "DE")).containsExactlyInAnyOrder("Berlin", "Munich", "Hamburg");
        assertThat(names("Milano, Roma e Torino", "IT")).containsExactlyInAnyOrder("Milan", "Rome", "Turin");
        assertThat(names("Helsinki, Tampere or Oulu", "FI")).containsExactlyInAnyOrder("Helsinki", "Tampere", "Oulu");
        assertThat(names("Espoo/Helsinki", "FI")).containsExactlyInAnyOrder("Espoo", "Helsinki");
        assertThat(names("Solna/Stockholm", "SE")).containsExactlyInAnyOrder("Solna", "Stockholm");
        assertThat(names("Winterthur/Zürich", "CH")).containsExactlyInAnyOrder("Winterthur", "Zurich");
        assertThat(names("Stockholm eller Malmö", "SE")).containsExactlyInAnyOrder("Stockholm", "Malmo");
        assertThat(names("Madrid - Barcelona", "ES")).containsExactlyInAnyOrder("Madrid", "Barcelona");
        assertThat(names("Fornebu (Oslo)", "NO")).containsExactlyInAnyOrder("Fornebu", "Oslo");
        for (String name : List.of("Berlin or Munich, Germany", "Berlin / Munich / Remote", "Berlin, Germany; Munich, Germany", "Berlin - Munich")) {
            assertThat(AdCities.of(List.of(name), List.of("DE"), null)).as(name).satisfies(all -> assertThat(all.inDoubt()).isFalse())
                    .extracting(all -> all.cities().stream().map(City::name).sorted().toList()).isEqualTo(List.of("Berlin", "Munich"));
        }
        assertThat(AdCities.of(List.of("Zürich, Switzerland or Berlin, Germany"), List.of("CH", "DE"), null).cities()).hasSize(2);
        assertThat(names("Alcobendas, Madrid", "ES")).containsExactly("Alcobendas"); // here the second one is the region
    }

    /** Madrid is also a region, with a hamlet called Bilbao. */
    @Test
    void aCityNextToAnotherOneIsNotItsRegion() {
        String[][] pairs = {{"ES", "Madrid", "Bilbao"}, {"DE", "Stuttgart", "Münster"}, {"IT", "Rome", "Trieste"}, {"IT", "Genoa", "Prato"}, {"ES", "Madrid", "Salamanca"}, {"IT", "Verona", "Ferrara"},
                {"PL", "Lublin", "Opole"}, {"BG", "Sofia", "Montana"}, {"FI", "Helsinki", "Espoo"}, {"SE", "Stockholm", "Solna"}, {"ES", "Barcelona", "Sabadell"}, {"CH", "Zurich", "Winterthur"},
                {"DE", "Düsseldorf", "Essen"}};
        for (String[] pair : pairs) {
            for (String between : List.of("; ", ", ", " / ", " - ", " or ")) {
                String both = pair[1] + between + pair[2];
                assertThat(names(both, pair[0])).as(both).containsExactlyInAnyOrder(pair[1], pair[2]);
                assertThat(AdCities.of(List.of(pair[1], pair[2]), List.of(pair[0]), both).cities().stream().map(City::name)).as(both).containsExactlyInAnyOrder(pair[1], pair[2]);
            }
        }
    }

    @Test
    void aNameWithAndInItIsOneCity() {
        assertThat(names("Son en Breugel, North Brabant, Netherlands", "NL")).containsExactly("Son en Breugel");
        assertThat(names("Berkel en Rodenrijs - South Holland", "NL")).containsExactly("Berkel en Rodenrijs");
        assertThat(names("Palau-solità i Plegamans, Barcelona", "ES")).hasSize(1).doesNotContain("Barcelona");
    }

    @Test
    void luxembourgAmongOtherCountriesIsNotACity() {
        assertThat(AdCities.of(List.of("Luxembourg / Germany / Belgium"), List.of("LU", "DE", "BE"), null).cities()).isEmpty();
        assertThat(names("Luxembourg", "LU")).containsExactly("Luxembourg");
    }

    @Test
    void theRegionIsTheOneOfItsCity() {
        assertThat(AdCities.of(List.of("Frankfurt/Brandenburg"), List.of("DE"), null).cities()).singleElement().extracting(City::region).isEqualTo("Brandenburg");
    }

    @Test
    void theyAreShownInEnglish() {
        assertThat(AdCities.inEnglish("Milano e Torino", List.of("IT"))).isEqualTo("Milan, Turin");
        assertThat(AdCities.inEnglish("Bolzano/Bozen", List.of("IT"))).isEqualTo("Bolzano");
        assertThat(AdCities.inEnglish("Kreuzberg", List.of("DE"))).isEqualTo("Kreuzberg");
        assertThat(AdCities.inEnglish("Berlin / Atlantis", List.of("DE"))).isEqualTo("Berlin / Atlantis");
    }

    @Test
    void onlyThePartThatIsNotInTheListIsUnknown() {
        assertThat(AdCities.unknownIn("Berlin / Atlantis / Remote", List.of("DE"))).containsExactly("Atlantis");
    }

    /** One of the two can be the right one, so the job is not left out of the other cities. */
    @Test
    void ifOneOfThemIsNotKnownThereIsADoubt() {
        assertThat(AdCities.of(List.of("Berlin", "Atlantis"), List.of("DE"), null).inDoubt()).isTrue();
        assertThat(AdCities.of(List.of("Berlin or Atlantis"), List.of("DE"), null)).satisfies(all -> assertThat(all.inDoubt()).isTrue())
                .satisfies(all -> assertThat(all.cities()).hasSize(1));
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
