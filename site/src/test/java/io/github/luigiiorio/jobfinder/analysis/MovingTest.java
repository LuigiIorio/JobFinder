package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Which ads say "Relocation welcome". The sentences are of real ads, read on 30 December 2026, or made like them. */
class MovingTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Relocation support",
            "We offer full visa and relocation support for international candidates",
            "Based in Berlin or ready to relocate",
            "You are based in Helsinki, or willing to relocate here.",
            "You live in the Paris area, or plan to move here.",
            "Not in Barcelona? We offer an attractive relocation package to join us in our Preply Barcelona Hub",
            "We are unable to consider candidates unwilling to be in Bochum, but we are willing to relocate the right candidate.",
            "relocation support is provided if required (only if you're located within the EU)",
            "Relocation support if you are not in Berlin yet",
            "If you're not based in Berlin we support relocation",
            "We can support with visa sponsorship from any location.",
            "We do sponsor and take over sponsorship of employment visas for this role.",
            "A relocation package when moving from abroad",
            "If you join Picnic from abroad, we'll cover your trip to Amsterdam",
            "Wir unterstützen dich beim Umzug nach Berlin",
            "Aide au déménagement à Paris",
            "Wsparcie relokacyjne do Krakowa"})
    void theAdTalksAboutMovingThereOrAboutAVisa(String sentence) {
        assertThat(says(false, sentence)).isEqualTo(Moving.WELCOME);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Work from anywhere.",
            "We hire globally. We believe you can do your best work from anywhere.",
            "This is a fully remote position open to candidates from any location.",
            "Fully remote team - choose where you live",
            "This role is open to candidates based in Europe.",
            // Help that perhaps is not for this job
            "For certain roles, we can help with relocation from anywhere in the world",
            "This position may be eligible for relocation assistance.",
            "Relocation assistance may also be provided for eligible roles.",
            "Relocation assistance may be provided",
            "Benefits vary by country and may include healthcare coverage, parental leave, relocation support",
            "Relocation bonus and visa/work permit support {for relo positions only}",
            // The opposite
            "We are unable to provide visa sponsorship or relocation for this role",
            "Cast AI does not provide any form of visa sponsorship",
            "Visa sponsorship is not available for this role",
            "Remote in all of Europe, no relocation needed",
            "Relocation isn't required",
            "This position is not eligible for visa sponsorship.",
            "We are unable to sponsor or take over sponsorship of an employment visa for this role",
            "This role is not eligible for immigration sponsorship or relocation assistance at this time",
            "This role isn't eligible for relocation & immigration support.",
            // Some weeks a year, not moving
            "Working from abroad - up to 6 weeks per calendar year",
            "Work from abroad for up to 30 days a year",
            // The sentence cannot be shown, and perhaps it is not about our countries
            "We offer relocation support to London"})
    void otherwiseItDoesNotSayIt(String sentence) {
        assertThat(says(false, sentence)).isNull();
    }

    @Test
    void aGuessHasNoSentenceToShow() {
        assertThat(Moving.of(false, new Origin(Origin.Source.INFERRED, "The ad offers relocation support."))).isNull();
        assertThat(Moving.of(false, null)).isNull();
        assertThat(Moving.of(null, null)).isNull();
    }

    @Test
    void whoMustAlreadyLiveThereIsWhatClaudeReadUnlessTheAdOffersAVisa() {
        assertThat(says(true, "You must be based in France.")).isEqualTo(Moving.MUST_ALREADY_LIVE_THERE);
        assertThat(says(true, "Applicants must currently reside in Ireland and be able to work in the country without requiring visa sponsorship."))
                .isEqualTo(Moving.MUST_ALREADY_LIVE_THERE);
        assertThat(says(true, "Applicants must live in Sweden and hold a valid visa.")).isEqualTo(Moving.MUST_ALREADY_LIVE_THERE);
        assertThat(Moving.of(true, null)).isEqualTo(Moving.MUST_ALREADY_LIVE_THERE);
        assertThat(says(true, "We are able to offer visa sponsorship for this role, but do require that someone is based in Spain for the role."))
                .isEqualTo(Moving.WELCOME);
    }

    private static Moving says(boolean residenceRequired, String sentence) {
        return Moving.of(residenceRequired, new Origin(Origin.Source.STATED, sentence));
    }
}
