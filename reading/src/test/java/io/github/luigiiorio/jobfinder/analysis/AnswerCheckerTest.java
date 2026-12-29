package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Place;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.RequiredLanguage;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Years;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnswerCheckerTest {

    @Test
    void keepsTheFactsWithTheirOrigin() {
        Facts facts = AnswerChecker.check(TestAnswers.good(), TestAnswers.TEXT);

        assertThat(facts.minYears()).isEqualTo(2);
        assertThat(facts.countries()).containsExactly("DE");
        assertThat(facts.origins())
                .containsEntry(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, "2+ years of experience with Java"))
                .containsEntry(Fact.SENIORITY,
                        new Origin(Origin.Source.INFERRED, "Asks for 2 years and does not lead anyone."));
    }

    @Test
    void whatTheAdDoesNotSayIsUnknown() {
        Facts facts = AnswerChecker.check(TestAnswers.good(), TestAnswers.TEXT);

        assertThat(facts.workMode()).isNull();
        assertThat(facts.origins()).doesNotContainKeys(Fact.WORK_MODE, Fact.RESIDENCE, Fact.CONTRACT_TYPE);
    }

    @Test
    void oneMadeUpSentenceMakesTheAnswerUnusable() {
        assertThatThrownBy(() -> AnswerChecker.check(TestAnswers.withMadeUpSentence(), TestAnswers.TEXT))
                .isInstanceOf(UnusableAnswerException.class)
                .hasMessageContaining("5+ years of experience");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2+  YEARS of experience\nwith Java.", "• 2+ years of experience with “Java”"})
    void spacesCaseAndFormattingDoNotCount(String evidence) {
        Years years = new Years(evidence, Optional.of(2));

        assertThat(AnswerChecker.check(TestAnswers.withYears(years), TestAnswers.TEXT).minYears()).isEqualTo(2);
    }

    @Test
    void aFactWithoutValueOrEvidenceIsUnusable() {
        assertUnusable(TestAnswers.withPlace(new Place(AnswerSource.STATED, "Berlin, Germany", List.of(), List.of())));
        assertUnusable(TestAnswers.withPlace(new Place(AnswerSource.INFERRED, " ", List.of("DE"), List.of())));
        assertUnusable(TestAnswers.withYears(new Years(" ", Optional.of(2))));
        assertUnusable(TestAnswers.withYears(new Years("2+ years of experience with Java", Optional.of(80))));
    }

    @Test
    void theProgrammingLanguagesHaveTheirYearsAndTheirSentence() {
        Facts facts = AnswerChecker.check(TestAnswers.withProgrammingLanguages("2+ years of experience with Java",
                new RequiredLanguage(" Java ", Optional.of(2), true)), TestAnswers.TEXT);

        // One language alone is not a choice
        assertThat(facts.programmingLanguages()).containsExactly(new ProgrammingLanguage("Java", 2, false));
        assertThat(facts.origins()).containsEntry(Fact.PROGRAMMING_LANGUAGES,
                new Origin(Origin.Source.STATED, "2+ years of experience with Java"));
    }

    @Test
    void ofTwoProgrammingLanguagesOneCanBeEnough() {
        Facts facts = AnswerChecker.check(TestAnswers.withProgrammingLanguages("experience with Java",
                new RequiredLanguage("Java", Optional.empty(), true), new RequiredLanguage("Kotlin", Optional.of(80), true)), TestAnswers.TEXT);

        assertThat(facts.programmingLanguages()).containsExactly(new ProgrammingLanguage("Java", null, true),
                new ProgrammingLanguage("Kotlin", null, true));
    }

    @Test
    void theSameProgrammingLanguageAlwaysHasTheSameName() {
        Facts facts = AnswerChecker.check(TestAnswers.withProgrammingLanguages("experience with Java",
                new RequiredLanguage("Golang", Optional.empty(), false), new RequiredLanguage("NodeJS", Optional.empty(), true),
                new RequiredLanguage("JS", Optional.of(3), true), new RequiredLanguage("typescript", Optional.empty(), false),
                new RequiredLanguage("COBOL", Optional.empty(), false)), TestAnswers.TEXT);

        // Two names of the same language are not a choice
        assertThat(facts.programmingLanguages()).containsExactly(new ProgrammingLanguage("Go", null, false),
                new ProgrammingLanguage("JavaScript", 3, false), new ProgrammingLanguage("TypeScript", null, false),
                new ProgrammingLanguage("COBOL", null, false));
    }

    /** They are only shown: a mistake here loses this fact and not the ad. */
    @Test
    void aMadeUpSentenceAboutProgrammingLanguagesDropsOnlyThem() {
        Facts facts = AnswerChecker.check(TestAnswers.withProgrammingLanguages("Strong Python required",
                new RequiredLanguage("Python", Optional.empty(), false)), TestAnswers.TEXT);

        assertThat(facts.programmingLanguages()).isEmpty();
        assertThat(facts.origins()).doesNotContainKey(Fact.PROGRAMMING_LANGUAGES);
        assertThat(facts.minYears()).isEqualTo(2);
    }

    @Test
    void theWholeEuIsNotACountryButIsAPlace() {
        Place anywhere = new Place(AnswerSource.INFERRED, "Remote in Europe.", List.of("eu"), List.of());

        assertThat(AnswerChecker.check(TestAnswers.withPlace(anywhere), TestAnswers.TEXT).countries())
                .containsExactly("EU", "DE");
    }

    /** 10 ads were lost on 28 December 2026, because Claude also gave the code of Kosovo. */
    @Test
    void aCountryWeDoNotKnowIsLeftOutAndTheRestStays() {
        Place withKosovo = new Place(AnswerSource.STATED, "Berlin, Germany", List.of("DE", "XK", "PL"), List.of("Berlin"));

        Facts facts = AnswerChecker.check(TestAnswers.withPlace(withKosovo), TestAnswers.TEXT);

        assertThat(facts.countries()).containsExactly("DE", "PL");
        assertThat(facts.cities()).containsExactly("Berlin");
        assertThat(facts.seniority()).isEqualTo(Seniority.JUNIOR);
        assertThat(facts.origins()).containsKey(Fact.PLACE);
    }

    @Test
    void withOnlyCountriesWeDoNotKnowThePlaceIsUnknown() {
        Place kosovo = new Place(AnswerSource.INFERRED, "The office is in Pristina.", List.of("XK"), List.of("Pristina"));

        Facts facts = AnswerChecker.check(TestAnswers.withPlace(kosovo), TestAnswers.TEXT);

        assertThat(facts.countries()).isEmpty();
        assertThat(facts.cities()).isEmpty();
        assertThat(facts.origins()).doesNotContainKey(Fact.PLACE);
        assertThat(facts.seniority()).isEqualTo(Seniority.JUNIOR);
    }

    @Test
    void withoutAnyYearsTheLevelStaysOnItsOwn() {
        Facts facts = AnswerChecker.check(TestAnswers.withYears(new Years("", Optional.empty())), TestAnswers.TEXT);

        assertThat(facts.minYears()).isNull();
        assertThat(facts.seniority()).isEqualTo(Seniority.JUNIOR);
        assertThat(facts.origins()).doesNotContainKey(Fact.MIN_YEARS).containsKey(Fact.SENIORITY);
    }

    @Test
    void technologiesThatAreNotInTheAdAreDropped() {
        assertThat(AnswerChecker.check(TestAnswers.good(), TestAnswers.TEXT).techStack()).containsExactly("Java");
    }

    @Test
    void technologiesHaveTheOrderOfTheAd() {
        JobText text = new JobText("Backend Developer, JavaScript and C++", "Berlin, Germany",
                TestAnswers.TEXT.description() + "\nReady to go further? You know kafka, Go and C, or Node JS");

        assertThat(AnswerChecker.check(TestAnswers.withTechStack("Node.js", "C", "Go", "Kafka", "Java", "C++", "JavaScript"), text)
                .techStack()).containsExactly("JavaScript", "C++", "Java", "Kafka", "Go", "C", "Node.js");
    }

    private static void assertUnusable(PostingAnswer answer) {
        assertThatThrownBy(() -> AnswerChecker.check(answer, TestAnswers.TEXT))
                .isInstanceOf(UnusableAnswerException.class);
    }
}
