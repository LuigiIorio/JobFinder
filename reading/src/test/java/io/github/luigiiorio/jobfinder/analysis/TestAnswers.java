package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;

/** Fake answers of Claude about the ad below. */
final class TestAnswers {

    static final String AD = """
            <h2>Backend Developer</h2><p>We&nbsp;build payments.</p>
            <ul><li>2+ years of experience with <b>Java</b></li><li>Fluent English is required</li></ul>""";

    static final JobText TEXT = new JobText("Backend Developer", "Berlin, Germany",
            "Backend Developer\nWe build payments.\n2+ years of experience with Java\nFluent English is required");

    private TestAnswers() {
    }

    static PostingAnswer good() {
        return withYears(new PostingAnswer.Years("2+ years of experience with Java", Optional.of(2)));
    }

    static PostingAnswer withMadeUpSentence() {
        return withYears(new PostingAnswer.Years("5+ years of experience", Optional.of(5)));
    }

    static PostingAnswer withYears(PostingAnswer.Years years) {
        return with(years, new PostingAnswer.Place(AnswerSource.STATED, "Berlin, Germany", List.of("DE"),
                List.of("Berlin")));
    }

    static PostingAnswer withPlace(PostingAnswer.Place place) {
        return with(new PostingAnswer.Years("", Optional.empty()), place);
    }

    static PostingAnswer withTechStack(String... names) {
        PostingAnswer good = good();
        return new PostingAnswer(good.softwareDeveloper(), good.place(), good.minYears(), good.seniority(),
                good.requiredLanguages(), good.residenceRequired(), good.workMode(), good.contractType(), good.requiredProgrammingLanguages(), List.of(names));
    }

    static PostingAnswer withProgrammingLanguages(String sentence, PostingAnswer.RequiredLanguage... languages) {
        PostingAnswer good = good();
        return new PostingAnswer(good.softwareDeveloper(), good.place(), good.minYears(), good.seniority(),
                good.requiredLanguages(), good.residenceRequired(), good.workMode(), good.contractType(),
                new PostingAnswer.ProgrammingLanguages(sentence, List.of(languages)), good.techStack());
    }

    static PostingAnswer withWorkMode(PostingAnswer.Mode workMode) {
        PostingAnswer good = good();
        return with(good.seniority(), good.requiredLanguages(), good.residenceRequired(), workMode);
    }

    static PostingAnswer withLevel(PostingAnswer.Level level) {
        PostingAnswer good = good();
        return with(level, good.requiredLanguages(), good.residenceRequired(), good.workMode());
    }

    static PostingAnswer with(PostingAnswer.Level level, PostingAnswer.Languages languages, PostingAnswer.Residence residence, PostingAnswer.Mode workMode) {
        PostingAnswer good = good();
        return new PostingAnswer(good.softwareDeveloper(), good.place(), good.minYears(), level, languages, residence, workMode,
                good.contractType(), good.requiredProgrammingLanguages(), good.techStack());
    }

    private static PostingAnswer with(PostingAnswer.Years years, PostingAnswer.Place place) {
        return new PostingAnswer(
                new PostingAnswer.YesNo(AnswerSource.STATED, "Backend Developer", Optional.of(true)),
                place,
                years,
                new PostingAnswer.Level("Asks for 2 years and does not lead anyone.", Optional.of(Seniority.JUNIOR), Optional.empty()),
                new PostingAnswer.Languages(AnswerSource.STATED, "Fluent English is required", List.of("English"), List.of()),
                new PostingAnswer.Residence(AnswerSource.NOT_STATED, "", Optional.empty(), List.of()),
                new PostingAnswer.Mode(AnswerSource.NOT_STATED, "", Optional.empty(), List.of()),
                new PostingAnswer.Contract(AnswerSource.NOT_STATED, "", Optional.empty()),
                new PostingAnswer.ProgrammingLanguages("", List.of()),
                List.of("Java", "Cobol"));
    }
}
