package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Languages;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.LanguagesSide;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Level;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Mode;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.ModeSide;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Place;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.RequiredLanguage;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Residence;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.ResidenceSide;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Years;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    private static final JobText HYBRID_AND_REMOTE = new JobText("Backend Developer", "Berlin, Germany", WorkMode.HYBRID,
            "Backend Developer\n2+ years of experience with Java\nFluent English is required\nGerman is a must\nGerman is a plus\nThis is a fully remote role");

    /** The page of the company says hybrid, the text says remote: nobody knows which one is right, so there is no value. */
    @Test
    void whatIsNotClearHasBothSidesAndNoValue() {
        Facts facts = AnswerChecker.check(TestAnswers.withWorkMode(notClear(
                new ModeSide(WorkMode.HYBRID, "Hybrid"), new ModeSide(WorkMode.REMOTE, "This is a fully remote role"))), HYBRID_AND_REMOTE);

        assertThat(facts.workMode()).isNull();
        assertThat(facts.origins()).doesNotContainKey(Fact.WORK_MODE);
        assertThat(facts.unclear()).containsOnly(Map.entry(Fact.WORK_MODE, List.of(
                new Side(List.of("HYBRID"), "Hybrid", true), new Side(List.of("REMOTE"), "This is a fully remote role", false))));
    }

    @Test
    void theLanguagesAndTheResidenceCanBeNotClearToo() {
        PostingAnswer good = TestAnswers.good();
        Facts facts = AnswerChecker.check(TestAnswers.with(good.seniority(),
                new Languages(AnswerSource.UNCLEAR, "", List.of(), List.of(
                        new LanguagesSide(List.of("English", "German"), "German is a must"), new LanguagesSide(List.of("English"), "German is a plus"))),
                new Residence(AnswerSource.UNCLEAR, "", Optional.empty(), List.of(
                        new ResidenceSide(true, "Berlin, Germany"), new ResidenceSide(false, "This is a fully remote role"))),
                good.workMode()), HYBRID_AND_REMOTE);

        assertThat(facts.requiredLanguages()).isEmpty();
        assertThat(facts.residenceRequired()).isNull();
        assertThat(facts.unclear().get(Fact.LANGUAGES)).extracting(Side::says).containsExactly(List.of("English", "German"), List.of("English"));
        assertThat(facts.unclear().get(Fact.RESIDENCE)).containsExactly(
                new Side(List.of("true"), "Berlin, Germany", true), new Side(List.of("false"), "This is a fully remote role", false));
    }

    @Test
    void notClearNeedsTwoDifferentAnswersThatAreInTheAd() {
        ModeSide remote = new ModeSide(WorkMode.REMOTE, "This is a fully remote role");

        for (Mode mode : List.of(notClear(), notClear(remote), notClear(remote, remote), notClear(remote, new ModeSide(WorkMode.ONSITE, "Office")))) {
            assertThatThrownBy(() -> AnswerChecker.check(TestAnswers.withWorkMode(mode), HYBRID_AND_REMOTE))
                    .isInstanceOf(UnusableAnswerException.class);
        }
    }

    /** The site already knows what the company chose, and tells where it comes from. */
    @Test
    void theWorkModeOfTheJobPageIsNotSaidByTheText() {
        for (String evidence : List.of("Hybrid", "<work_mode>Hybrid", "Work mode on the job page: Hybrid")) {
            Mode mode = new Mode(AnswerSource.STATED, evidence, Optional.of(WorkMode.HYBRID), List.of());

            assertThat(AnswerChecker.check(TestAnswers.withWorkMode(mode), HYBRID_AND_REMOTE).workMode()).isNull();
        }
    }

    @Test
    void theSameLanguagesInAnotherOrderAreOneAnswer() {
        PostingAnswer good = TestAnswers.good();
        Languages same = new Languages(AnswerSource.UNCLEAR, "", List.of(), List.of(
                new LanguagesSide(List.of("English", "German"), "German is a must"), new LanguagesSide(List.of("German", "English"), "German is a plus")));

        assertThatThrownBy(() -> AnswerChecker.check(TestAnswers.with(good.seniority(), same, good.residenceRequired(), good.workMode()), HYBRID_AND_REMOTE))
                .isInstanceOf(UnusableAnswerException.class).hasMessageContaining("two different answers");
    }

    /** It would become an unknown place, and the job would not be shown. */
    @Test
    void thePlaceCannotBeNotClear() {
        PostingAnswer answer = TestAnswers.withPlace(new PostingAnswer.Place(AnswerSource.UNCLEAR, "", List.of("DE"), List.of("Berlin")));

        assertThatThrownBy(() -> AnswerChecker.check(answer, TestAnswers.TEXT)).isInstanceOf(UnusableAnswerException.class)
                .hasMessageContaining("can be not clear");
    }

    @ParameterizedTest
    @CsvSource({"MID,SENIOR,SENIOR", "SENIOR,MID,MID", "JUNIOR,MID,MID", "JUNIOR,SENIOR,", "MID,MID,", "MID,,", ",MID,"})
    void aSecondLevelMustBeNextToTheFirst(Seniority level, Seniority other, Seniority expected) {
        Facts facts = AnswerChecker.check(TestAnswers.withLevel(new Level("Both are possible", Optional.ofNullable(level), Optional.ofNullable(other))),
                TestAnswers.TEXT);

        assertThat(facts.seniority()).isEqualTo(level);
        assertThat(facts.otherSeniority()).isEqualTo(expected);
    }

    private static Mode notClear(ModeSide... sides) {
        return new Mode(AnswerSource.UNCLEAR, "", Optional.empty(), List.of(sides));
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

    /** CreateFuture and Mapbox, 30 December 2026: ".NET" and "Node.js" are not names of languages, and the ad seemed to ask for none. */
    @Test
    void aPlatformCountsAsItsLanguage() {
        Facts facts = AnswerChecker.check(TestAnswers.withProgrammingLanguages("experience with Java",
                new RequiredLanguage("Java", Optional.empty(), true), new RequiredLanguage(".NET", Optional.empty(), true),
                new RequiredLanguage("Node.js", Optional.empty(), true)), TestAnswers.TEXT);

        assertThat(facts.programmingLanguages()).containsExactly(new ProgrammingLanguage("Java", null, true),
                new ProgrammingLanguage("C#", null, true), new ProgrammingLanguage("JavaScript", null, true));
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
