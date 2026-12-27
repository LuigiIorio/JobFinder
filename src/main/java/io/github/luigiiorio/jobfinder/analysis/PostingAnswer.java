package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.luigiiorio.jobfinder.analysis.Analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;

/**
 * The form Claude has to fill in: the SDK turns this class into a JSON schema, so the answer always has this shape.
 * It is not trusted yet: AnswerChecker turns it into Facts.
 */
public record PostingAnswer(
        YesNo softwareDeveloper,
        Place place,
        Years minYears,
        Level seniority,
        Languages requiredLanguages,
        YesNo residenceRequired,
        Mode workMode,
        Contract contractType,
        @JsonPropertyDescription("Technologies the job uses or asks for, each written exactly as in the ad")
        List<String> techStack) {

    public enum AnswerSource {
        STATED, INFERRED, NOT_STATED
    }

    /** The facts that the ad can either say or let us understand. */
    interface Sourced {
        AnswerSource source();

        String evidence();
    }

    public record YesNo(AnswerSource source, String evidence, Optional<Boolean> value) implements Sourced {
    }

    public record Place(AnswerSource source, String evidence,
                        @JsonPropertyDescription("ISO 3166-1 alpha-2 codes such as DE, or EU")
                        List<String> countries,
                        @JsonPropertyDescription("English names, such as Munich")
                        List<String> cities) implements Sourced {
    }

    /** No source: the years are always a fact written in the ad, or there is no value. */
    public record Years(@JsonPropertyDescription("The sentence with the years, copied from the ad. Empty without a value")
                        String sentence,
                        Optional<Integer> value) {
    }

    /** No source: the level is always inferred, because every company names its levels in its own way. */
    public record Level(@JsonPropertyDescription("Why this level, in one short English sentence. Empty without a value")
                        String explanation,
                        Optional<Seniority> value) {
    }

    public record Languages(AnswerSource source, String evidence,
                            @JsonPropertyDescription("English names, such as German")
                            List<String> languages) implements Sourced {
    }

    public record Mode(AnswerSource source, String evidence, Optional<WorkMode> value) implements Sourced {
    }

    public record Contract(AnswerSource source, String evidence, Optional<ContractType> value) implements Sourced {
    }
}
