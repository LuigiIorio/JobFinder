package io.github.luigiiorio.jobfinder.city;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.city.CityFinder.Answer;
import io.github.luigiiorio.jobfinder.city.CityFinder.Found;
import io.github.luigiiorio.jobfinder.filter.Cities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The cities are the real ones. "DE FR" are the countries of the ad, "-" is an ad without them. */
class CityFinderTest {

    /** One city, one number, whatever the language, the alphabet, the capital letters, the accents and the signs are. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Milan       | IT | Milan, Milano, Mailand, MILANO, milano, Μιλάνο, Милан, Mediolan, Milán
            Bolzano     | IT | Bolzano, Bozen, Bolzano/Bozen, Bozen - Bolzano, Bolzano (BZ)
            Athens      | GR | Athens, Αθήνα, ΑΘΗΝΑ, Athen, Athína, Atene
            Sofia       | BG | Sofia, София, Sofiya, СОФИЯ
            Nicosia     | CY | Nicosia, Λευκωσία, Lefkosia
            Munich      | DE | Munich, München, Munchen, Muenchen, MÜNCHEN, Munich office, 80331 München, Monaco di Baviera
            Frankfurt   | DE | Frankfurt, Frankfurt am Main, Frankfurt a.M., Frankfurt a. M., Frankfurt/Main, Frankfurt (Main), FRANKFURT AM MAIN
            Krakow      | PL | Krakow, Kraków, Cracow, Krakau
            Lodz        | PL | Łódź, Lodz, LODZ
            Malaga      | ES | Málaga, Malaga
            Malmo       | SE | Malmö, Malmo, Malmoe
            Aarhus      | DK | Aarhus, Århus
            Copenhagen  | DK | København, Kopenhagen, Copenhagen
            St. Gallen  | CH | St. Gallen, Sankt Gallen, Saint Gallen, St Gallen
            The Hague   | NL | The Hague, Den Haag, 's-Gravenhage
            Freiburg im Breisgau | DE | Freiburg, Freiburg i.Br., Freiburg im Breisgau
            Villeneuve-d'Ascq    | FR | Villeneuve d'Ascq, Villeneuve-d’Ascq, VILLENEUVE D ASCQ
            Metzingen   | DE | Metzingen, Metzingen HQ
            Bari        | IT | Bari
            Weßling     | DE | Weßling, Wessling
            Padua       | IT | Padova, Padua, PADOVA
            Heraklion   | GR | Heraklion, Irakleion
            Castellammare di Stabia | IT | C.mare di Stabia (NA)
            Chiclana de la Frontera | ES | Chiclana de la Fra.
            Český Krumlov | CZ | Č. Krumlov
            Bohumín     | CZ | Bohumín
            Hinnerup    | DK | Hinnerup
            Lohr am Main | DE | Lohr a. Main
            Bergisch Gladbach | DE | Berg. Gladbach
            Königstein im Taunus | DE | Königstein i. Ts.
            Havlíčkův Brod | CZ | Havl. Brod
            Santa Croce sull'Arno | IT | S. Croce sull'Arno
            Ivanić-Grad | HR | Ivanić-Grad, Ivanic Grad
            Călărași    | RO | Călărași
            Weil am Rhein | DE | Weil am Rhein, Weil a. Rh.
            Ústí nad Orlicí | CZ | Ústí n. Orl., Usti nad Orlici
            Pruszcz Gdański | PL | Pruszcz Gd.
            Hesperange  | LU | Hesperange, Hesperingen
            Bauska      | LV | LV-3901 Bauska
            Saldus      | LV | Saldus novads
            San Lorenzo de El Escorial | ES | San Lorenzo de El Escorial
            Borgarnes   | IS | Borgarnes
            Blankenfelde-Mahlow | DE | Blankenfelde-Mahlow, Mahlow
            Antibes     | FR | Antibes, Juan-les-Pins, Antibes Juan-les-Pins
            Prague      | CZ | Praha, Praha 4, Prague 4, Praha 8, Praag
            Ottobrunn   | DE | Ottobrunn
            Rottenburg  | DE | Rottenburg am Neckar
            Wettenberg  | DE | Wettenberg
            Bærum       | NO | Bærum, Baerum
            Järfälla    | SE | Järfälla
            """)
    void aCityIsTheSameInEveryLanguage(String name, String country, String written) {
        assertThat(written.split(",")).allSatisfy(one -> assertThat(nameOf(one, country, null)).as(one).isEqualTo(name));
        assertThat(Arrays.stream(written.split(",")).map(one -> find(one, country, null).city().id()).distinct()).hasSize(1);
    }

    /** The country and the region of the ad decide between two cities with the same name. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", delimiter = '|', textBlock = """
            Valencia              | ES | -                                | Valencia, Valencian Community
            Valencia              | -  | -                                | Valencia, Valencian Community
            Frankfurt             | DE | Frankfurt, Brandenburg, Germany  | Frankfurt (Oder), Brandenburg
            Frankfurt an der Oder | DE | -                                | Frankfurt (Oder), Brandenburg
            Frankfurt (Oder)      | DE | -                                | Frankfurt (Oder), Brandenburg
            Halle                 | DE | -                                | Halle, Saxony-Anhalt
            Salamanca             | ES | -                                | Salamanca, Castile and León
            Walldorf              | DE | -                                | Walldorf, Baden-Württemberg
            Alcobendas, Madrid    | ES | -                                | Alcobendas, Community of Madrid
            Assago (Milano)       | IT | -                                | Assago, Lombardy
            Frankfurt, Brandenburg | DE | -                               | Frankfurt (Oder), Brandenburg
            Neustadt an der Weinstraße | DE | -                           | Neustadt an der Weinstraße, Rhineland-Palatinate
            Berlin                | DE | -                                | Berlin, State of Berlin
            Paris                 | FR US | -                             | Paris, Île-de-France
            """)
    void theCountryAndTheRegionDecide(String name, String countries, String place, String expected) {
        City city = find(name, countries, place).city();

        assertThat(city.name() + ", " + city.region()).isEqualTo(expected);
    }

    @Test
    void inDoubtThereIsNoAnswer() {
        assertThat(find("Neustadt", "DE", null).answer()).isEqualTo(Answer.IN_DOUBT);
        assertThat(find("Chodov", "CZ", null).answer()).isEqualTo(Answer.IN_DOUBT); // a town, or the larger part of Prague
        assertThat(find("Neustadt", "DE", null).city()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"Nice, FR", "Essen, DE", "Split, HR", "Best, NL", "Zug, CH", "Luxembourg, LU", "Cork, IE", "Bath, NL"})
    void aNameCanAlsoBeAWordOrACountry(String name, String country) {
        assertThat(find(name, country, null)).extracting(Found::answer, found -> found.city() == null ? null : found.city().name())
                .containsExactly(Answer.FOUND, name);
    }

    /** An area of a city is the city, but a town next to it stays itself. */
    @ParameterizedTest
    @CsvSource({"Kreuzberg, DE, Berlin", "'Kreuzberg, Berlin', DE, Berlin", "Berlin-Mitte, DE, Berlin", "Södermalm, SE, Stockholm", "Paris 9e, FR, Paris",
            "9th arrondissement of Paris, FR, Paris", "Dublin 8, IE, Dublin", "Assago, IT, Assago", "Issy-les-Moulineaux, FR, Issy-les-Moulineaux",
            "Garching, DE, Garching", "Amstelveen, NL, Amstelveen", "Favoriten, AT, Vienna", "'Wien, Favoriten', AT, Vienna", "Eixample, ES, Barcelona",
            "'Madrid, Chamberí', ES, Madrid", "Újbuda, HU, Budapest", "Budapest XI. kerület, HU, Budapest", "Mokotów, PL, Warsaw", "Warszawa-Mokotów, PL, Warsaw",
            "Karlín, CZ, Prague", "Lambrate, IT, Milan", "Valby, DK, Copenhagen", "København V, DK, Copenhagen", "Lasnamäe, EE, Tallinn", "Kista, SE, Stockholm",
            "Zürich-Oerlikon, CH, Zurich", "Stuttgart-Vaihingen, DE, Stuttgart", "München-Pasing, DE, Munich", "Ixelles, BE, Brussels",
            "Marousi, GR, Marousi", "Schwechat, AT, Schwechat", "Offenbach, DE, Offenbach", "Solna, SE, Solna", "Puteaux, FR, Puteaux", "Bærum, NO, Bærum"})
    void aPartOfACityIsTheCity(String name, String country, String expected) {
        assertThat(nameOf(name, country, null)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"Puglia, IT", "Bavaria, DE", "Bayern, DE", "Brandenburg, DE", "Greater Munich, DE", "Munich area, DE", "Greater Paris Metropolitan Region, FR",
            "Limburg, NL", "Catalonia, ES", "Germany, DE", "Lombardia, IT"})
    void aRegionIsNotACity(String name, String country) {
        assertThat(find(name, country, null)).isEqualTo(new Found(Answer.NOT_A_CITY, null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Via Roma 5, 20121 Milano            | IT | Milan
            20121 Milano (MI)                   | IT | Milan
            46015 Valencia                      | ES | Valencia
            Friedrichstraße 68, 10117 Berlin    | DE | Berlin
            D-70173 Stuttgart                   | DE | Stuttgart
            75009 Paris                         | FR | Paris
            Milano, Lombardia, Italia           | IT | Milan
            Hauptstraße 5, 80331 München        | DE | Munich
            Bahnhofstrasse 10, 8001 Zürich      | CH | Zurich
            1017 BZ Amsterdam                   | NL | Amsterdam
            20121 Milano MI                     | IT | Milan
            """)
    void theCityIsFoundInAnAddress(String address, String country, String expected) {
        assertThat(nameOf(address, country, null)).isEqualTo(expected);
    }

    @Test
    void aSmallMistakeIsCorrectedOnlyIfOneCityCanBeMeant() {
        assertThat(nameOf("Barcelone", "ES", null)).isEqualTo("Barcelona");
        assertThat(nameOf("Amsterdm", "NL", null)).isEqualTo("Amsterdam");
        assertThat(nameOf("Stuttgard", "DE", null)).isEqualTo("Stuttgart");
        // Too short, or more than one can be meant: no guess
        assertThat(List.of("Berln", "Müchen", "Neustad")).allSatisfy(name ->
                assertThat(find(name, "DE", null).answer()).as(name).isIn(Answer.UNKNOWN, Answer.IN_DOUBT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "?", "Remote", "HQ", "Home office", "Atlantis", "On-site", "Remote/Hybrid/On-site", "Deutschland", "Hauptstraße 5", "-", "1234", "()", "🏙"})
    void whatIsNotACityHasNoAnswer(String name) {
        assertThat(find(name, "DE", null).city()).isNull();
        assertThat(find(name, "-", null).city()).isNull();
    }

    @Test
    void aCityOfAnotherCountryIsNotOneOfOurs() {
        assertThat(find("Toronto", "CA", null).answer()).isEqualTo(Answer.OUTSIDE);
        assertThat(find("Vienna", "US", null).city()).isNull();
        assertThat(find("Berlin", "FR", null).city()).isNull();
    }

    /** Milan is also "Mirano" for somebody, but Mirano is a town. */
    @ParameterizedTest
    @CsvSource({"Mirano, IT, Milan", "Turi, IT, Turin", "Aken, DE, Aachen"})
    void theNameOfATownIsNotTheOneOfALargerCityInAnotherLanguage(String name, String country, String notThis) {
        assertThat(nameOf(name, country, null)).isNotEqualTo(notThis);
    }

    /** For an ad that forgot a country. Never for a small town, or for a name in another language. */
    @Test
    void aLargeCityIsKnownWithoutItsCountry() {
        assertThat(CityFinder.largeCity("Athens")).map(City::country).contains("GR");
        assertThat(List.of("España", "Sverige", "On", "Metzingen", "Google", "Frankfurt Hahn")).allSatisfy(name -> assertThat(CityFinder.largeCity(name)).as(name).isEmpty());
    }

    /** GeoNames has them as towns of their own. */
    @ParameterizedTest
    @CsvSource({"Mestre, IT, Venice", "Marghera, IT, Venice", "Venezia, IT, Venice", "Petržalka, SK, Bratislava", "Bratislava - Petržalka, SK, Bratislava", "Staré Mesto, SK, Bratislava",
            "Fordon, PL, Bydgoszcz", "Vegesack, DE, Bremen", "Travemünde, DE, Lübeck", "Worringen, DE, Cologne", "Myyrmäki, FI, Vantaa", "Paris La Défense, FR, Paris",
            "Sandyford, IE, Dublin", "Blanchardstown, IE, Dublin", "Tallaght, IE, Dublin", "Leopardstown, IE, Dublin", "Praha 4 - Chodov, CZ, Prague"})
    void aQuarterIsItsCity(String name, String country, String city) {
        assertThat(nameOf(name, country, null)).isEqualTo(city);
    }

    @ParameterizedTest
    @CsvSource({"Swords, IE, Swords", "Dún Laoghaire, IE, Dún Laoghaire", "Schiphol, NL, Schiphol", "Schiphol-Rijk, NL, Schiphol", "Hoofddorp, NL, Hoofddorp",
            "Fiumicino, IT, Fiumicino", "Espoo, FI, Espoo", "El Ejido, ES, El Ejido", "Nacka, SE, Nacka"})
    void aTownNextToALargeCityIsItself(String name, String country, String city) {
        assertThat(nameOf(name, country, null)).isEqualTo(city);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Unterföhring, Germany | DE | Unterföhring", "Germering, Germany | DE | Germering", "Hjørring, Denmark | DK | Hjørring",
            "Unterfoehring bei München | DE | Unterföhring", "Ismaning bei München | DE | Ismaning", "Umeå kommun | SE | Umeå", "Bruxelles-Ville | BE | Brussels", "Hybrid in Berlin | DE | Berlin",
            "Comune di Milano | IT | Milan", "гр. Варна | BG | Varna", "St Julians | MT | St. Julian's", "Il-Belt Valletta | MT | Valletta", "Tg. Mureș | RO | Târgu Mureș",
            "Trondhjem | NO | Trondheim", "Freiburg i. Üe. | CH | Fribourg", "Risch-Rotkreuz | CH | Rotkreuz", "Walldorf (Baden) | DE | Walldorf", "Ηράκλειο | GR | Heraklion",
            "Mittlerer Ring 5, 80331 München | DE | Munich"})
    void theWordsAroundTheNameAreNotInTheWay(String name, String country, String city) {
        assertThat(nameOf(name, country, null)).isEqualTo(city);
    }

    @Test
    void theRegionOfTheAdDecides() {
        assertThat(find("Munster, Lower Saxony", "DE", null).city().region()).isEqualTo("Lower Saxony");
        assertThat(find("Munster", "DE", "Munster, Lower Saxony").city().region()).isEqualTo("Lower Saxony");
        assertThat(find("Münster", "DE", null).city().region()).isEqualTo("North Rhine-Westphalia");
    }

    /** Germany has the most cities with the same name. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Halle, NRW | North Rhine-Westphalia", "33790 Halle | North Rhine-Westphalia", "06108 Halle | Saxony-Anhalt", "Halle/Saale | Saxony-Anhalt",
            "Halle | Saxony-Anhalt", "29633 Munster | Lower Saxony", "48143 Münster | North Rhine-Westphalia", "Frankfurt (Oder), Germany | Brandenburg", "15230 Frankfurt (Oder) | Brandenburg",
            "60329 Frankfurt | Hesse", "90762 Fürth | Bavaria"})
    void thePostCodeOrTheRegionSaysWhichOne(String name, String region) {
        assertThat(find(name, "DE", null).city().region()).isEqualTo(region);
    }

    /** "Fürth" alone is the one in Bavaria. */
    @Test
    void aWordThatWeDoNotKnowAfterACityWithANamesakeIsADoubt() {
        assertThat(find("Fürth (Odenwald)", "DE", null).answer()).isNotEqualTo(Answer.UNKNOWN).isNotEqualTo(Answer.OUTSIDE);
        assertThat(find("Clermont (60)", "FR", null).city()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Getafe, Community of Madrid, Spain | ES | Getafe", "Zamora, Castile and León, Spain | ES | Zamora", "Leudelange, Luxembourg | LU | Leudelange",
            "Lucca (LU) | IT | Lucca", "Reggio Emilia (RE) | IT | Reggio Emilia", "Nyon, Vaud, Switzerland | CH | Nyon", "Weil der Stadt, Baden-Württemberg | DE | Weil der Stadt",
            "Neustadt an der Weinstraße, Rhineland-Palatinate, Germany | DE | Neustadt an der Weinstraße", "Mantes-la-Ville, Île-de-France | FR | Mantes-la-Ville", "Egkomi, Nicosia | CY | Engomi",
            "Ballina, Co. Mayo | IE | Ballina", "Iași, Moldova, Romania | RO | Iasi"})
    void theRegionAfterTheCityIsNotOneMore(String name, String country, String city) {
        assertThat(nameOf(name, country, null)).isEqualTo(city);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Kirchheim u. Teck | DE | Kirchheim unter Teck", "Bad Homburg v. d. H. | DE | Bad Homburg", "Friedrichshafen am Bodensee | DE | Friedrichshafen",
            "Sesto S. Giovanni (MI) | IT | Sesto San Giovanni", "2860 Søborg | DK | Søborg", "FL-9495 Triesen | LI | Triesen", "Hall i. T. | AT | Hall in Tirol", "Gorzów Wlkp. | PL | Gorzów Wielkopolski",
            "Roznov p. R. | CZ | Rožnov pod Radhoštěm", "Komárno | SK | Komárno", "Rm. Vâlcea | RO | Râmnicu Vâlcea", "Msida MSD 1440 | MT | Msida", "Rakvere linn | EE | Rakvere",
            "Trzin pri Ljubljani | SI | Trzin", "Montana | BG | Montana"})
    void abbreviationsAreKnown(String name, String country, String city) {
        assertThat(nameOf(name, country, null)).isEqualTo(city);
    }

    /** Kastrup was missing, and one letter away there is a quarter of Aarhus. */
    @Test
    void aMistakeNeverMakesTheQuarterOfACity() {
        assertThat(nameOf("Kastrup", "DK", null)).isEqualTo("Kastrup");
        assertThat(find("Kattrub", "DK", null).city()).isNull();
    }

    @Test
    void aWordOfEveryDayIsNotAVillage() {
        assertThat(List.of("Any", "EU", "Nord", "All", "Centro", "Centrum", "Bodensee")).allSatisfy(name -> assertThat(find(name, "-", null).answer()).isEqualTo(Answer.NOT_A_CITY));
        assertThat(CityFinder.largeCity("South Dublin")).isEmpty();
    }

    @Test
    void aVeryLongNameDoesNotTakeLong() {
        assertThat(find("Berlin, " + "a b ".repeat(20_000), "DE", null).city().name()).isEqualTo("Berlin");
    }

    @Test
    void aCityHasANamesakeOnlyInItsCountry() {
        assertThat(CityFinder.hasANamesake(find("Halle", "DE", null).city())).isTrue();
        assertThat(CityFinder.hasANamesake(find("Valencia", "ES", null).city())).isFalse();
        assertThat(CityFinder.hasANamesake(find("Augsburg", "DE", null).city())).isFalse();
    }

    @Test
    void everyMainCityIsInTheListWithItsName() {
        for (Map.Entry<String, List<String>> country : Cities.all().entrySet()) {
            assertThat(country.getValue()).allSatisfy(name -> {
                City city = find(name, country.getKey(), null).city();
                assertThat(city).as(name).isNotNull();
                assertThat(city.name()).isEqualTo(name);
                assertThat(city.population()).as(name).isGreaterThan(20_000 - (name.equals("Valletta") ? 15_000 : 0));
                assertThat(CityFinder.byId(city.id())).contains(city);
                assertThat(CityFinder.countryOf(city.id())).isEqualTo(country.getKey());
            });
        }
        assertThat(CityFinder.byId(1)).isEmpty();
        assertThat(CityFinder.byId(-5)).isEmpty();
    }

    @Test
    void aDistrictIsNotAnotherNameOfItsCity() {
        City berlin = find("Kreuzberg", "DE", null).city();

        assertThat(CityFinder.isItsName(berlin, "Berlino")).isTrue();
        assertThat(CityFinder.isItsName(berlin, "Kreuzberg")).isFalse();
    }

    /** What the search of the site answers to who writes a city without open jobs. */
    @ParameterizedTest
    @ValueSource(strings = {"Gdynia", "gdynia", "Gdynia, Poland", "Gdynia Poland", "Gdynia, Pomerania, Poland", "Poznan", "Zürich", "Catania", "Luxembourg",
            "London", "Neustadt", "Reggio", "Santa Cruz", "Luxembourg, Luxembourg", "El Ejido", "La Zubia, Spain", "Valence, France", "Valence France"})
    void theNameOfACityIsRight(String text) {
        assertThat(CityFinder.isAnEnglishName(text)).isTrue();
    }

    /** Roma is also a small town in Sweden, Praha a hamlet, Vienne a town in France: most people who write them mean the large city. */
    @ParameterizedTest
    @ValueSource(strings = {"Milano", "Milano, Italy", "Gdynia, France", "Roma", "Praha", "Vienne", "Wien", "Gdyn", "Gdinya", "Kreuzberg", "Italy", "Saxony", "Bavaria", "", " ", ",", "asdf"})
    void theNameOfACityIsWrong(String text) {
        assertThat(CityFinder.isAnEnglishName(text)).isFalse();
    }

    /** In GeoNames there are "Ejido, El" and "Kipfenberg, Markt". Who writes "El Ejido" in the search would not find it. */
    @Test
    void noCityHasACommaInItsName() {
        CityList list = CityList.all();
        assertThat(IntStream.range(0, list.size()).filter(place -> list.kind(place) == CityList.Kind.CITY).mapToObj(list::name)).noneMatch(name -> name.contains(","));
        assertThat(nameOf("El Ejido", "ES", null)).isEqualTo("El Ejido");
        assertThat(nameOf("El Espinar", "ES", null)).isEqualTo("El Espinar");
        assertThat(nameOf("Barrios, Los", "ES", null)).isEqualTo("Los Barrios");
        assertThat(nameOf("La Puebla del Río", "ES", null)).isEqualTo("La Puebla del Río");
        assertThat(nameOf("Kipfenberg", "DE", null)).isEqualTo("Kipfenberg");
        assertThat(nameOf("Leibnitz", "AT", null)).isEqualTo("Leibnitz");
    }

    private static String nameOf(String name, String countries, String place) {
        City city = find(name, countries, place).city();
        return city == null ? null : city.name();
    }

    private static Found find(String name, String countries, String place) {
        return CityFinder.find(name, countries == null || countries.equals("-") ? List.of() : List.of(countries.split(" ")), place);
    }
}
