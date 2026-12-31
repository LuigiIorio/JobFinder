package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.city.City;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    /** Each one was wrong once: the first word was not known, and the job was only in the city after it. The third column is "-" if there is only a region. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"LU | Capellen, Luxembourg | Capellen", "PT | Sta. Maria da Feira, Aveiro | Santa Maria da Feira", "RO | Sf. Gheorghe, Covasna | Sfântu Gheorghe",
            "ES | S. Cugat, Barcelona | Sant Cugat del Vallès", "IT | Settimo T.se, Torino | Settimo Torinese", "IT | Bassano d. Grappa, Vicenza | Bassano del Grappa",
            "PT | V.N. Gaia, Porto | Vila Nova de Gaia", "CZ | Jablonec n. N., Liberec | Jablonec nad Nisou", "GR | Koropi, Attiki, Greece | Koropi", "GR | Nea Ionia, Attiki | Nea Ionia",
            "NL | Son en Breugel / Eindhoven | Eindhoven, Son en Breugel", "IT | Gravina in Puglia / Bari | Bari, Gravina in Puglia", "NO | Mo i Rana / Bodø | Bodø, Mo i Rana",
            "PL | Świdnica, Polska | Świdnica", "PL | Tarnowo Podgórne k/Poznania | Tarnowo Podgórne", "SK | Nové Mesto n/V, Trenčín | Nové Mesto nad Váhom", "CZ | Hradec Kr., Czechia | Hradec Králové",
            "HR | Zagreb ili Split | Split, Zagreb", "ES | Madrid / España | Madrid", "NL | Amsterdam / Nederland | Amsterdam",
            "ES | España | -", "ES | Cataluña, España | -", "NL | Noord-Holland, Nederland | -", "BE | Limburg, België | -", "GR | Kreta | -", "ES | Tenerife | -", "GR | Attiki, Greece | -",
            "NL | Gelderland, Nederland | -"})
    void aNameIsReadToTheEnd(String country, String name, String cities) {
        AdCities found = AdCities.of(List.of(name), List.of(country), null);

        assertThat(found.cities().stream().map(City::name).sorted().toList()).isEqualTo(cities.equals("-") ? List.of() : List.of(cities.split(", ")));
        assertThat(found.inDoubt()).isFalse();
    }

    /** Then the job is also shown to who looks for another city. */
    @Test
    void aWordThatWeDoNotKnowBeforeTheCityIsADoubt() {
        for (String name : List.of("Póvoa Nova, Porto", "Busto X., Varese")) {
            assertThat(AdCities.of(List.of(name), List.of("PT", "IT"), null).inDoubt()).as(name).isTrue();
        }
        assertThat(AdCities.of(List.of("Weena 505, 3013 AL Rotterdam"), List.of("NL"), null).inDoubt()).isFalse();
        assertThat(AdCities.of(List.of("Wil, Aargau"), List.of("CH"), null)).isEqualTo(new AdCities(Set.of(), true));
    }

    /** A town has the same name, and nothing says that it is not that one. */
    @Test
    void aQuarterWithTheNameOfATownNearby() {
        AdCities inTheAd = AdCities.of(List.of("Vaihingen, Stuttgart"), List.of("DE"), null);

        assertThat(inTheAd.cities()).singleElement().extracting(City::name).isEqualTo("Stuttgart");
        assertThat(inTheAd.inDoubt()).isTrue();
        assertThat(AdCities.of(List.of("Vaihingen"), List.of("DE"), "Stuttgart-Vaihingen, Germany").cities()).singleElement().extracting(City::name).isEqualTo("Stuttgart");
    }

    /** Many streets have the name of the city where they go. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Tallinn | EE | Pärnu mnt 139, Tallinn
            Tallinn | EE | Tallinn, Narva mnt 5
            Vilnius | LT | Vilnius, Kauno g. 16
            Vilnius | LT | Vilnius, Ukmergės g. 126
            Vecsés  | HU | Vecsés, Lőrinci út 59.
            Lodz    | PL | Gdańska 7, 90-001 Łódź
            Madrid  | ES | Orense 34, 28020 Madrid
            Milan   | IT | Piazza Roma 5, 20121 Milano
            """)
    void aStreetIsNotACity(String city, String country, String name) {
        assertThat(names(name, country)).containsExactly(city);
    }

    /** The two letters after a post code can be the start of the name, and the "or" of a language can be in the middle of one. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            La Rinconada  | ES | 41309 La Rinconada (Sevilla)
            La Rochelle   | FR | 17000 La Rochelle
            St. Gallen    | CH | 9000 St. Gallen
            Utrecht       | NL | 3511 AB Utrecht
            Berkel en Rodenrijs | NL | 2651 AB Berkel en Rodenrijs
            Berkel en Rodenrijs, Zoetermeer | NL | Berkel en Rodenrijs of Zoetermeer
            Gravina in Puglia | IT | 70024 Gravina in Puglia
            Altamura, Gravina in Puglia | IT | Gravina in Puglia e Altamura
            Sankt Johann in Tirol | AT | 6380 St. Johann in Tirol
            Xylofagou     | CY | Ξυλοφάγου, Λάρνακα
            """)
    void aNameWithAPostCodeOrAnOrInside(String cities, String country, String name) {
        assertThat(names(name, country)).containsExactlyInAnyOrder(cities.split(", "));
    }

    /** Skalica is a town, and the district of Holíč: who looks for it still sees the job. */
    @Test
    void aTownThatIsAlsoTheDistrictOfTheFirstOneIsADoubt() {
        assertThat(AdCities.of(List.of("Holíč, Skalica"), List.of("SK"), null).inDoubt()).isTrue();
    }

    /** One name for two towns: nobody who looks for one of them loses the job. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Cergy, Pontoise     | FR | Cergy-Pontoise
            Roubaix, Tourcoing  | FR | Roubaix-Tourcoing
            Sittard, Geleen     | NL | Sittard-Geleen
            Ikast, Brande       | DK | Ikast-Brande
            Louvain-la-Neuve, Ottignies | BE | Ottignies-Louvain-la-Neuve
            Milan, Rome         | IT | Milano-Roma
            Berlin, Munich      | DE | Berlin – Munich
            Paris, Lyon         | FR | Paris • Lyon
            Budapest, Vecsés    | HU | Budapest – Vecsés
            Alkmaar             | NL | Netherlands > Alkmaar
            Stuttgart           | DE | Stuttgart-Vaihingen
            Sankt Veit an der Glan | AT | St. Veit/Glan, Kärnten
            Waidhofen an der Ybbs, Vienna | AT | Waidhofen/Ybbs oder Wien
            Frankfurt (Oder), Berlin | DE | Frankfurt/Oder oder Berlin
            Limassol, Larnaca, Nicosia | CY | Limassol, Larnaca, Nicosia
            Frankfurt, Essen | DE | Frankfurt, Essen
            Freiburg im Breisgau, Hamburg | DE | Freiburg / Hamburg
            Freiburg im Breisgau, Hamburg | DE | Freiburg, Hamburg
            Wertheim, Tauberbischofsheim | DE | Wertheim und/oder Tauberbischofsheim
            Caldaro sulla Strada del Vino | IT | Kaltern an der Weinstraße, Bozen
            Kirchdorf an der Krems, Linz | AT | Kirchdorf/Krems - Linz
            Chalon-sur-Saône, Dijon | FR | Chalon/Saône ou Dijon
            Bolzano, Milan | IT | Milano o Bolzano/Bozen
            """)
    void twoCitiesInOneName(String cities, String country, String name) {
        assertThat(names(name, country)).containsExactlyInAnyOrder(cities.split(", "));
    }

    /** Many regions have the name of a village, or of a part of a city far away. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Drammen       | NO | Drammen, Viken, Norway
            Arnsberg      | DE | Arnsberg (Sauerland)
            -             | DE | Sauerland
            Kaiserslautern | DE | Kaiserslautern (Pfalz)
            Siófok        | HU | Siofok, Balaton
            Gallipoli     | IT | Gallipoli (Salento)
            Joensuu       | FI | Joensuu, Karjala
            Egersund      | NO | Egersund, Dalane
            Aalborg       | DK | Vesterbro, Aalborg
            Porto         | PT | Baixa, Porto
            """)
    void aRegionIsNotAVillageFarAway(String city, String country, String name) {
        assertThat(names(name, country)).isEqualTo(city.equals("-") ? List.of() : List.of(city));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Antwerp    | BE | 2600 Berchem
            Antwerp    | BE | Deurne
            Stockholm  | SE | Skärholmen
            Bergen     | NO | Kokstad, Bergen
            Winterthur | CH | Winterthur Wülflingen
            Salamanca  | ES | Salamanca
            Thessaloniki, Sindos | GR | Thessaloniki / Sindos Industrial Area
            Kolossi    | CY | Κολόσσι
            Zell       | CH | Zell, Zürich
            Saint-Sulpice | CH | Saint-Sulpice (VD)
            Mariehamn  | FI | Maarianhamina, Ahvenanmaa
            Vila Franca de Xira | PT | Vila Franca Xira, Lisboa
            Megara     | GR | Μέγαρα Αττικής
            Lodi, Milan | IT | Milano oppure Lodi
            Bonn, Cologne | DE | Bonn, Köln
            Bremerhaven | DE | Bremerhaven, Bremen
            Kuřim      | CZ | Kuřim u Brna
            Kayl       | LU | Käl, Lëtzebuerg
            Esch-sur-Alzette | LU | Luxembourg - Esch-sur-Alzette
            Luxembourg | LU | Luxembourg, Luxembourg
            Marina di Carrara, Carrara | IT | Marina di Carrara, Carrara (MS)
            Katwijk    | NL | Katwijk aan Zee, Zuid-Holland
            Leidschendam, Voorburg | NL | Leidschendam-Voorburg, Netherlands
            Colmar-Berg | LU | Colmar-Berg (Goodyear)
            Ås         | NO | Ås, Akershus
            Frankfurt (Oder) | DE | Frankfurt/O.
            Parekklisha | CY | Παρεκκλησιά, Λεμεσός
            Verl       | DE | 33415 Verl
            Leuven     | BE | Heverlee, Belgium
            Leuven     | BE | Kessel-Lo
            Leverkusen | DE | Opladen
            Weinstadt  | DE | Weinstadt
            Geldern    | DE | Geldern
            Vilagarcía de Arousa | ES | Villagarcía de Arosa, Pontevedra
            Hendrik-Ido-Ambacht | NL | H.I. Ambacht
            Larissa    | GR | Λάρισα
            Aarhus     | DK | 8520 Lystrup
            Hvanneyri  | IS | Hvanneyri, Borgarbyggð
            Riga, Ropaži | LV | Ropaži / Rīga
            Sandvika   | NO | Sandvika
            Barcelona  | ES | Barcelona Spain
            Bucharest  | RO | Romania-Bucharest Office
            Porto      | PT | PT Porto
            """)
    void quartersAndSmallTowns(String cities, String country, String name) {
        assertThat(names(name, country)).containsExactlyInAnyOrder(cities.split(", "));
    }

    /** The two letters of a state of America are also villages here: Or, Mo, Ål. */
    @Test
    void theStateOfAnAmericanCityIsNotAVillage() {
        assertThat(AdCities.of(List.of("Portland, OR / Stockholm"), List.of("US", "SE"), null).cities()).extracting(City::name).containsExactly("Stockholm");
        assertThat(AdCities.of(List.of("Birmingham, AL / Oslo"), List.of("US", "NO"), null).cities()).extracting(City::name).containsExactly("Oslo");
    }

    /** The two cities are almost as large, and one of them would lose its jobs. */
    @Test
    void aShortNameOfTwoCitiesIsADoubt() {
        assertThat(AdCities.of(List.of("Reggio"), List.of("IT"), null)).isEqualTo(new AdCities(Set.of(), true));
        assertThat(AdCities.of(List.of("Bad Soden"), List.of("DE"), null).inDoubt()).isTrue();
        for (String name : List.of("Reggio Emilia", "Reggio Calabria", "Aix-les-Bains", "Bad Soden am Taunus")) {
            AdCities one = AdCities.of(List.of(name), List.of("IT", "FR", "DE"), null);
            assertThat(one.inDoubt()).as(name).isFalse();
            assertThat(one.cities()).extracting(City::name).containsExactly(name);
        }
    }

    /** We do not know if it is the village near Thessaloniki, or Heraklion. */
    @Test
    void aVillageWithTheNameOfALargeCityIsADoubt() {
        assertThat(AdCities.of(List.of("Ηράκλειο, Θεσσαλονίκη"), List.of("GR"), null)).isEqualTo(new AdCities(Set.of(), true));
        assertThat(AdCities.of(List.of("Navàs, Barcelona"), List.of("ES"), null).inDoubt()).isTrue();
    }

    /** The town is hidden from nobody: it has more people than the quarter of Oslo with its name. */
    @Test
    void aTownWithTheNameOfASmallQuarterIsADoubt() {
        assertThat(AdCities.of(List.of("Vestby, Oslo"), List.of("NO"), null).inDoubt()).isTrue();
    }

    /** We do not know if it is the country or one more city: who looks for Luxembourg sees the job too. */
    @Test
    void luxembourgBeforeATownIsADoubt() {
        assertThat(AdCities.of(List.of("Luxembourg, Esch-sur-Alzette"), List.of("LU"), null).inDoubt()).isTrue();
    }

    /** The country and the city have one name. */
    @Test
    void luxembourgAfterTheCitiesOfAnotherCountry() {
        assertThat(AdCities.of(List.of("Metz, Thionville, Luxembourg"), List.of("FR", "LU"), null).cities()).extracting(City::name)
                .containsExactlyInAnyOrder("Metz", "Thionville", "Luxembourg");
    }

    /** There are two towns called Malsch near Karlsruhe: we do not know which one, but it is not Karlsruhe. */
    @Test
    void theRegionOfATownInDoubtIsNotItsCity() {
        assertThat(AdCities.of(List.of("Malsch, Karlsruhe"), List.of("DE"), null)).isEqualTo(new AdCities(Set.of(), true));
        assertThat(names("San Miniato, Pisa", "IT")).containsExactly("San Miniato");
        assertThat(AdCities.of(List.of("Newcastle, Dublin"), List.of("IE"), null)).isEqualTo(new AdCities(Set.of(), true));
        assertThat(names("El Escorial, Madrid", "ES")).containsExactly("El Escorial");
        assertThat(names("Thisted, Thy", "DK")).containsExactly("Thisted");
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
