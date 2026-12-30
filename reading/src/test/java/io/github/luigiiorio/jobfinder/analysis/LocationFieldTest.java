package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LocationFieldTest {

    /** Taktile, 28 December 2026: the text has three of the four cities of the field. */
    @Test
    void aCityThatIsOnlyInTheFieldIsAdded() {
        Facts facts = correct("Berlin Office; Iasi Office; London Office; Dublin", "our Berlin HQ, the London office, or the Iasi hub",
                List.of("DE", "GB", "RO"), List.of("Berlin", "London", "Iasi"));

        assertThat(facts.countries()).containsExactly("DE", "GB", "RO", "IE");
        assertThat(facts.cities()).containsExactly("Berlin", "London", "Iasi", "Dublin");
        assertThat(facts.origins().get(Fact.PLACE).evidence()).isEqualTo("our Berlin HQ, the London office, or the Iasi hub");
    }

    /** Axelera, 28 December 2026: remote in many countries, and offices that the text does not name. */
    @Test
    void theOfficesAreAddedAndTheRemotePlacesAreNot() {
        Facts facts = correct("Europe (incl. UK); Luxembourg; Madrid (remote); Paris (on-site); Milan (on-site); Athens (on-site); Munich (on-site)",
                "Work fully remotely from any European country", List.of("EU", "IT"), List.of("Milan"));

        assertThat(facts.cities()).containsExactly("Milan", "Paris", "Athens", "Munich");
        assertThat(facts.countries()).containsExactly("EU", "IT", "LU", "ES", "FR", "GR", "DE");
    }

    /** Constructor, 28 December 2026: the sentence is about the whole company. */
    @Test
    void remoteInOneCountryIsNotRemoteAnywhere() {
        Facts facts = correct("Remote (Germany)", "Fully remote team - choose where you live", List.of("DE", "EU"), List.of());

        assertThat(facts.countries()).containsExactly("DE");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Remote (Germany) | You can work from anywhere in Europe",
            "Remote - Europe  | choose where you live",
            "Berlin           | choose where you live",
            "Remote; Germany  | choose where you live",
            "Remote (DE)      | choose where you live"})
    void whenInDoubtAnywhereStays(String location, String evidence) {
        assertThat(correct(location, evidence, List.of("DE", "EU"), List.of()).countries()).containsExactly("DE", "EU");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Berlin, Germany; Dublin, Ohio",
            "Berlin; Valencia, Venezuela",
            "Berlin; London",
            "Berlin; a town nobody knows",
            "München; Dortmund (remote)",
            "Deutschland",
            "Berlin, Germany"})
    void whatIsNotSurelyAnOfficeIsNotAdded(String location) {
        Facts facts = facts("Berlin and Munich", List.of("DE"), List.of("Berlin", "Munich"));

        assertThat(LocationField.correct(facts, text(location))).isSameAs(facts);
    }

    /** Doctolib and Blockchain.com, 29 December 2026: the page of the company says Paris, the text a town next to it, or London. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Paris, France  | FR | Levallois | FR    | Levallois,Paris",
            "Paris          | GB | London    | GB,FR | London,Paris",
            "Munich; Vienna | AT | Vienna    | AT,DE | Vienna,Munich",
            "Germany        | AT | Vienna    | AT,DE | Vienna"})
    void ifTheTextIsAboutAnotherPlaceBothAreKept(String location, String country, String city, String countries, String cities) {
        Facts facts = correct(location, "Location: " + city, List.of(country), List.of(city));

        assertThat(facts.countries()).containsExactly(countries.split(","));
        assertThat(facts.cities()).containsExactly(cities.split(","));
    }

    /** The ways of writing a place found in the ads. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Berlin, Munich, Hamburg              | Berlin,Hamburg,Munich",
            "Germany - Berlin                     | Berlin",
            "Hybrid - Köln, NRW                   | Cologne",
            "Köln-Ost                             | Cologne",
            "Headquarters (Eindhoven, Netherlands) | Eindhoven",
            "Switzerland (Lausanne)               | Lausanne",
            "Kraków Office                        | Krakow",
            "Luxembourg                           | ''",
            "Luxembourg, Luxembourg               | Luxembourg",
            "Bergen op Zoom, Netherlands          | ''",
            "Bergen op Zoom                       | ''",
            "Bruxelles                            | Brussels"})
    void theCitiesAreFoundWhereverTheyAre(String location, String cities) {
        assertThat(correct(location, "anywhere in Europe", List.of("EU"), List.of()).cities())
                .containsExactlyInAnyOrder(cities.isEmpty() ? new String[0] : cities.split(","));
    }

    /** Real fields of 29 December 2026: they are in California. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "CA - Valencia                          | US | Valencia",
            "Valencia: McBean Pkwy / Town Center Dr | US | Santa Clarita",
            "Valencia                               | VE | Valencia"})
    void aCityWithTheSameNameInAnotherCountryAddsNothing(String location, String country, String city) {
        Facts facts = facts("The office is in " + city, List.of(country), List.of(city));

        assertThat(LocationField.correct(facts, text(location))).isSameAs(facts);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Frankfurt, Germany    | DE | Frankfurt am Main",
            "Brussels              | BE | Bruxelles",
            "Prague, Czech Republic | CZ | Prague"})
    void theSameCityWithAnotherNameIsNotAddedTwice(String location, String country, String city) {
        Facts facts = facts("The office is in " + city, List.of(country), List.of(city));

        assertThat(LocationField.correct(facts, text(location))).isSameAs(facts);
    }

    @Test
    void noneOfTheCitiesOfTheFilterIsAddedTwice() {
        Cities.all().forEach((country, cities) -> cities.forEach(city -> {
            Facts facts = facts("The office is in " + city, List.of(country), List.of(city));
            for (String location : List.of(city, city + ", " + AllowedCountries.nameOf(country), AllowedCountries.nameOf(country) + " - " + city)) {
                assertThat(LocationField.correct(facts, text(location))).as(location).isSameAs(facts);
            }
        }));
    }

    @Test
    void aCountryCanHaveAnotherName() {
        assertThat(correct("Remote, Czech Republic", "Vienna", List.of("AT"), List.of("Vienna")).countries()).containsExactly("AT", "CZ");
    }

    /** The command can run again on the ads that are already correct. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Remote (Germany)               | Work from anywhere in Europe | EU",
            "Remote - Spain                 | choose where you live        | EU",
            "Remote, Germany; Remote, Poland | Work from anywhere in Europe | EU",
            "Remote (Germany)               | choose where you live        | DE,EU",
            "Berlin; Paris                  | our London office            | GB",
            "San Francisco; Dublin; Berlin, Germany | our office           | US",
            "Madrid (remote); Milan         | our offices                  | IT"})
    void aSecondTimeNothingChanges(String location, String evidence, String countries) {
        Facts once = correct(location, evidence, List.of(countries.split(",")), List.of());

        assertThat(LocationField.correct(once, text(location))).isSameAs(once);
        assertThat(once.countries().contains("EU")).isEqualTo(evidence.contains("Europe"));
    }

    /** Real ads of 29 December 2026: the page has the city where the company looks for people, or its other offices. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Munich                      | NZ       | Auckland  | We welcome who is looking to relocate to Auckland, New Zealand. The job is hybrid.",
            "Bratislava, Slovakia        | HU       | Budapest  | (Relocation to Budapest, HU)",
            "Barcelona, Barcelona, Spain | DE       | Berlin    | Please note this role would require relocation to Berlin, Germany.",
            "Munich, Bavaria, Germany    | DE       | Bremen    | This role is based at our daughter company Krause Automation in Bremen.",
            "Zurich; Stuttgart           | CH       | Zurich    | This role is based in our Zurich office, offering a vibrant ecosystem.",
            "Berlin; Copenhagen          | DK       | Copenhagen | This is a full-time position based in Copenhagen.",
            "Berlin; Copenhagen          | DK       | Copenhagen | The role is a full-time one based in Copenhagen.",
            "Shenzhen; Madrid            | CN       | Shenzhen  | This full-time position is based in our Ultralytics office in Shenzhen, China.",
            "Malmö                       | GB,CZ,IT |           | We are aiming to hire someone in the the UK, Czechia or Italy.",
            "Croatia; Cyprus; Ireland    | BG,HR,GR |           | We accept candidates residing in the following countries: Bulgaria, Croatia, Greece."})
    void whatTheTextSaysPlainlyIsEnough(String location, String countries, String city, String sentence) {
        Facts facts = facts(sentence, List.of(countries.split(",")), city == null ? List.of() : List.of(city));

        assertThat(LocationField.correct(facts, new JobText("Developer", location, sentence))).isSameAs(facts);
        assertThat(LocationField.correct(facts, new JobText("Developer " + sentence, location, "We build payments."))).isSameAs(facts);
    }

    /** Back Market, 30 December 2026: the job page says Paris, where the company is, and a line of the text says where the job is. */
    @Test
    void aLineThatSaysWhereTheJobIsIsEnough() {
        Facts facts = facts("Based in Bordeaux, France", List.of("FR"), List.of("Bordeaux"));

        assertThat(LocationField.correct(facts, new JobText("Senior Analytics Engineer", "Paris", "Who we are\n📍 Based in Bordeaux, France\nYour team")))
                .isSameAs(facts);
        // Inside a sentence it can be about the company
        assertThat(LocationField.correct(facts, new JobText("Senior Analytics Engineer", "Paris", "We are a company based in Bordeaux, France")).cities())
                .containsExactly("Bordeaux", "Paris");
    }

    /** Real ads of 29 December 2026, as if Claude had found only one of their places. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Bucharest; Timisoara        | RO | Bucharest | This role is based out of our Bucharest or Timisoara Office. | Bucharest,Timisoara | RO",
            "Paris; Bordeaux             | FR | Paris     | The position is based in Paris or Bordeaux.                 | Paris,Bordeaux      | FR",
            "Dublin; Warsaw; Berlin      | IE | Dublin    | This role is based in London (UK), Dublin (IE), or Warsaw (PL). | Dublin,Warsaw   | IE,PL",
            "Warsaw; Berlin; Barcelona   | PL | Warsaw    | We are open to candidates based in Europe; Warsaw is preferred. | Warsaw,Berlin,Barcelona | PL,DE,ES",
            "Munich, Germany             | DE | Berlin    | This position is based in Germany.                          | Berlin,Munich       | DE",
            "Munich, Germany             | DE | Berlin    | We are hiring in Germany, Spain and Poland.                 | Berlin,Munich       | DE",
            "Munich, Germany             | DE | Berlin    | The job is remote, and our team is based in Berlin.         | Berlin,Munich       | DE",
            "Rotterdam                   | NL | Amsterdam | No relocation to Amsterdam is needed.                       | Amsterdam,Rotterdam | NL",
            "Kraków; Berlin              | PL | Warsaw    | This role is based in Warsaw or Kraków.                     | Warsaw,Krakow       | PL",
            "Liechtenstein               | CH | Zurich    | This role is based in Zurich.                               | Zurich              | CH",
            "Berlin                      | DE | München   | This role is based in our Munich office.                    | München             | DE"})
    void whatTheSameSentenceNamesStays(String location, String country, String city, String sentence, String cities, String countries) {
        Facts facts = LocationField.correct(facts(sentence, List.of(country), List.of(city)), new JobText("Developer", location, sentence));

        assertThat(facts.cities()).containsExactly(cities.split(","));
        assertThat(facts.countries()).containsExactly(countries.split(","));
    }

    /** The field is more precise than the text, or the text does not say plainly that the job is only there. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Milan, Italy  | IT |           | We want to hire someone in Italy.            | Milan",
            "Paris, France | FR | Levallois | Location: Levallois. Hybrid work setup.      | Levallois,Paris",
            "Paris, France | FR | Lille     | The team works for the warehouses of Lille.  | Lille,Paris"})
    void inTheSameCountryTheCityOfTheFieldIsStillAdded(String location, String country, String city, String sentence, String expected) {
        Facts facts = facts(sentence, List.of(country), city == null ? List.of() : List.of(city));

        assertThat(LocationField.correct(facts, new JobText("Developer", location, sentence)).cities()).containsExactly(expected.split(","));
    }

    @Test
    void anUnknownPlaceStaysUnknown() {
        Facts facts = facts("", List.of(), List.of());

        assertThat(LocationField.correct(facts, text("Berlin; Paris"))).isSameAs(facts);
    }

    private static Facts correct(String location, String evidence, List<String> countries, List<String> cities) {
        return LocationField.correct(facts(evidence, countries, cities), text(location));
    }

    private static JobText text(String location) {
        return new JobText("Backend Developer", location, "We build payments.\nOur locations are many");
    }

    private static Facts facts(String evidence, List<String> countries, List<String> cities) {
        return new Facts(true, countries, cities, null, null, List.of(), null, null, null, List.of(),
                evidence.isEmpty() ? Map.of() : Map.of(Fact.PLACE, new Origin(Origin.Source.STATED, evidence)));
    }
}
