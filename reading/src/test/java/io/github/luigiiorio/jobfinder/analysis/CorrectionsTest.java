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

    private static Facts languages(String evidence, Origin.Source source, String required) {
        return new Facts(true, List.of("PL"), List.of(), null, null, Arrays.asList(required.split(",")), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(source, evidence)));
    }
}
