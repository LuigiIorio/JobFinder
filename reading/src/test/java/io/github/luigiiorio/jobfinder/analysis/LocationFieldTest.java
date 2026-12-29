package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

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
        assertThat(facts.origins().get(Fact.PLACE).evidence()).isEqualTo("Berlin Office; Iasi Office; London Office; Dublin");
    }

    /** Axelera, 28 December 2026: remote in many countries, and offices that the text does not name. */
    @Test
    void theOfficesAreAddedAndTheRemotePlacesAreNot() {
        Facts facts = correct("Europe (incl. UK); Luxembourg; Madrid (remote); Paris (on-site); Milan (on-site); Athens (on-site); Munich (on-site)",
                "Work fully remotely from any European country", List.of("EU", "IT"), List.of("Milan"));

        assertThat(facts.cities()).containsExactly("Milan", "Paris", "Athens", "Munich");
        assertThat(facts.countries()).containsExactly("EU", "IT", "FR", "GR", "DE");
    }

    /** Constructor, 28 December 2026: the sentence is about the whole company. */
    @Test
    void remoteInOneCountryIsNotRemoteAnywhere() {
        Facts facts = correct("Remote (Germany)", "Fully remote team - choose where you live", List.of("DE", "EU"), List.of());

        assertThat(facts.countries()).containsExactly("DE");
        assertThat(facts.origins().get(Fact.PLACE)).isEqualTo(new Origin(Origin.Source.STATED, "Remote (Germany)"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Remote (Germany) | You can work from anywhere in Europe",
            "Remote - Europe  | choose where you live",
            "Berlin           | choose where you live",
            "Remote; Germany  | choose where you live",
            "Remote (Spain)   | choose where you live"})
    void whenInDoubtAnywhereStays(String location, String evidence) {
        assertThat(correct(location, evidence, List.of("DE", "EU"), List.of()).countries()).containsExactly("DE", "EU");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Berlin, Germany; Dublin, Ohio",
            "Berlin; Valencia, Venezuela",
            "Berlin; London",
            "Berlin; a town nobody knows",
            "Berlin; Paris - Remote",
            "München; Paris (remote)",
            "Berlin, Germany"})
    void whatIsNotSurelyAnOfficeIsNotAdded(String location) {
        Facts facts = facts("Berlin and Munich", List.of("DE"), List.of("Berlin", "Munich"));

        assertThat(LocationField.correct(facts, text(location))).isSameAs(facts);
    }

    @Test
    void ifTheTextIsAboutAnotherPlaceTheTextWins() {
        Facts facts = facts("The office is in Hamburg", List.of("DE"), List.of("Hamburg"));

        assertThat(LocationField.correct(facts, text("Berlin; Paris"))).isSameAs(facts);
    }

    /** pplwise and SumUp, 29 December 2026: the field has the offices of the company, the text the one of this job. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Munich; Vienna  | Vienna  | AT | 📍 Location: Vienna preferred (remote within Austria)",
            "Berlin; Sofia   | Berlin  | DE | Location: Berlin, Germany",
            "Berlin; Sofia   | Berlin  | DE | Job location:Berlin"})
    void ifTheTextSaysTheLocationTheTextWins(String location, String city, String country, String line) {
        Facts facts = facts(city, List.of(country), List.of(city));

        assertThat(LocationField.correct(facts, new JobText("Developer", location, "We build payments.\n" + line + "\nJava"))).isSameAs(facts);
    }

    @Test
    void aLocationLineAboutAnotherPlaceDoesNotCount() {
        Facts facts = facts("our Berlin HQ", List.of("DE"), List.of("Berlin"));

        assertThat(LocationField.correct(facts, new JobText("Developer", "Berlin; Dublin", "Location: Europe")).cities()).containsExactly("Berlin", "Dublin");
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
