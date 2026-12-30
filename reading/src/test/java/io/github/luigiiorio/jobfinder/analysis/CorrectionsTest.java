package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CorrectionsTest {

    private static final JobText TEXT = new JobText("Backend Developer", "Poland", "We build payments.");

    /** Real reasons of 29 December 2026: remote in one country does not mean that one must already be there. */
    @ParameterizedTest
    @ValueSource(strings = {
            "The remote work is limited to people located in Spain, and the ad offers no relocation help.",
            "The role is remote but based in Poland, and the salary range applies to residents of the specified country only.",
            "The job is done from the Warsaw office or remotely only within Poland, and the ad offers no relocation help."})
    void remoteInOneCountryDoesNotMeanAlreadyLivingThere(String reason) {
        Facts corrected = Corrections.correct(residence(true, Origin.Source.INFERRED, reason), TEXT);

        assertThat(corrected.residenceRequired()).isNull();
        assertThat(corrected.origins()).containsOnlyKeys(Fact.PLACE);
        assertThat(corrected.countries()).containsExactly("PL");
    }

    @Test
    void whatTheAdSaysStays() {
        for (Facts facts : List.of(
                residence(true, Origin.Source.STATED, "Remote: you must already live in Poland"),
                residence(false, Origin.Source.INFERRED, "The job is remote-first and open to all of Europe."))) {
            assertThat(Corrections.correct(facts, TEXT)).isSameAs(facts);
        }
    }

    /** Perk, Mistral and Pinterest, 30 December 2026: help for who moves, but perhaps not for this job. */
    @ParameterizedTest
    @ValueSource(strings = {
            "For certain roles, we can help with relocation from anywhere in the world",
            "Benefits vary by country and may include healthcare coverage, parental leave, retirement plans, relocation support",
            "This position may be eligible for relocation assistance."})
    void helpThatPerhapsIsNotForThisJobIsNotOpenToRelocation(String sentence) {
        JobText text = new JobText("Backend Developer", "Poland", "We build payments.\n" + sentence);

        assertThat(Corrections.correct(residence(false, Origin.Source.STATED, sentence), text).residenceRequired()).isNull();
        assertThat(Corrections.correct(residence(false, Origin.Source.INFERRED, "The ad lists relocation support."), text).residenceRequired()).isNull();
    }

    /** 29 December 2026: 5 ads of 100. That a job is open in a few countries does not say that one can move there. */
    @ParameterizedTest
    @ValueSource(strings = {
            "We build payments.",
            "Please note that we are unable to sponsor visas.",
            "We don't offer relocation support.",
            "Visa sponsorship is not available for this role",
            "Work from anywhere in Europe for up to 30 days a year"})
    void aFewCountriesAreNotOpenToRelocation(String description) {
        Facts facts = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");

        Facts corrected = Corrections.correct(facts, new JobText("Backend Developer", "Remote", description));

        assertThat(corrected.residenceRequired()).isNull();
        assertThat(corrected.origins()).containsOnlyKeys(Fact.PLACE);
        assertThat(corrected.countries()).containsExactly("PL", "DE");
    }

    /** Tigera, Tripledot, voize and Xebia, 30 December 2026: the "not" and the "may be" are about something else, or the job is anywhere in the EU. */
    @ParameterizedTest
    @ValueSource(strings = {
            "If you're not in the [Vancouver] area today, we'll cover reasonable relocation expenses",
            "Reasonable relocation support is available and remote work may be considered",
            "Work when and from where you work best, anywhere in the EU/EEA",
            "Work from the European Union region and a work permit are required"})
    void aRealOfferStays(String sentence) {
        JobText text = new JobText("Backend Developer", "Remote", "We build payments.\n" + sentence);
        Facts guessed = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");
        Facts stated = openToRelocation(Origin.Source.STATED, sentence, "PL");

        assertThat(Corrections.correct(guessed, text)).isSameAs(guessed);
        assertThat(Corrections.correct(stated, text)).isSameAs(stated);
    }

    @Test
    void whoReallyWelcomesWhoMovesStaysOpenToRelocation() {
        JobText help = new JobText("Backend Developer", "Remote", "We build payments.\nVisa sponsorship and relocation support for who joins us");
        JobText bothSentences = new JobText("Backend Developer", "Remote", "Benefits may include relocation support.\nWe help you to relocate to Warsaw.");
        Facts guessed = openToRelocation(Origin.Source.INFERRED, "The job can be done from two countries.", "PL", "DE");
        Facts anywhere = openToRelocation(Origin.Source.INFERRED, "The job can be done from anywhere in Europe.", "PL", "EU");
        Facts stated = openToRelocation(Origin.Source.STATED, "We offer visa sponsorship", "PL", "DE");

        assertThat(Corrections.correct(guessed, help)).isSameAs(guessed);
        assertThat(Corrections.correct(guessed, bothSentences)).isSameAs(guessed);
        assertThat(Corrections.correct(anywhere, TEXT)).isSameAs(anywhere);
        assertThat(Corrections.correct(stated, TEXT)).isSameAs(stated);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Full business-level fluency in Norwegian and/or English | English         | English,Norwegian
            Fluent in German or English                             | German          | German,English
            B2+ Ukrainian/Russian, and good English                 | English,Russian | English,Russian,Ukrainian
            """)
    void theOtherLanguageOfAChoiceIsAdded(String sentence, String required, String expected) {
        assertThat(Corrections.correct(languages(sentence, Origin.Source.STATED, required), TEXT).requiredLanguages())
                .containsExactly(expected.split(","));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Full fluency in Norwegian and/or English               | STATED   | Norwegian,English
            Fluent in English and German                           | STATED   | English
            Fluent English; Dutch or French                        | STATED   | English
            Fluent English, Dutch or French                        | STATED   | English
            English (German or English is a plus)                  | STATED   | English
            German or English skills are von Vorteil               | STATED   | English
            Dutch/English speaking environment                     | STATED   | English
            We work in German/English teams, fluent English needed | STATED   | English
            Bilingual French/English                               | STATED   | English
            The ad is in English and names German or English teams | INFERRED | English
            """)
    void whenInDoubtTheLanguagesStay(String sentence, Origin.Source source, String required) {
        Facts facts = languages(sentence, source, required);

        assertThat(Corrections.correct(facts, TEXT)).isSameAs(facts);
    }

    private static Facts residence(boolean value, Origin.Source source, String evidence) {
        return new Facts(true, List.of("PL"), List.of(), null, null, List.of(), value, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(source, evidence), Fact.PLACE, new Origin(Origin.Source.STATED, "Poland")));
    }

    private static Facts openToRelocation(Origin.Source source, String evidence, String... countries) {
        return new Facts(true, List.of(countries), List.of(), null, null, List.of(), false, null, null, List.of(),
                Map.of(Fact.RESIDENCE, new Origin(source, evidence), Fact.PLACE, new Origin(Origin.Source.STATED, "Remote")));
    }

    private static Facts languages(String evidence, Origin.Source source, String required) {
        return new Facts(true, List.of("PL"), List.of(), null, null, Arrays.asList(required.split(",")), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(source, evidence)));
    }
}
