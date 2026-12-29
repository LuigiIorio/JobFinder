package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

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
        Residence residenceRequired,
        Mode workMode,
        Contract contractType,
        ProgrammingLanguages requiredProgrammingLanguages,
        @JsonPropertyDescription("Technologies the job uses or asks for, each written exactly as in the ad")
        List<String> techStack) {

    private static final String SIDES = "Empty, unless the source is UNCLEAR: then the two answers of the ad";
    private static final String SIDE = "The words that say it, copied from the ad";

    public enum AnswerSource {
        STATED, INFERRED,
        /** The ad contradicts itself. Only for the facts with their sides. */
        UNCLEAR,
        NOT_STATED
    }

    /** The facts that the ad can either say or let us understand. */
    interface Sourced {
        AnswerSource source();

        String evidence();
    }

    public record YesNo(AnswerSource source, String evidence, Optional<Boolean> value) implements Sourced {
    }

    public record Residence(AnswerSource source, String evidence, Optional<Boolean> value,
                            @JsonPropertyDescription(SIDES) List<ResidenceSide> sides) implements Sourced {

        public Residence {
            sides = sides == null ? List.of() : sides; // the check of a block can leave them out
        }
    }

    public record ResidenceSide(boolean says, @JsonPropertyDescription(SIDE) String evidence) {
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
                        Optional<Seniority> value,
                        @JsonPropertyDescription("Only if a reader would hesitate between two levels next to each other") Optional<Seniority> otherValue) {

        public Level {
            otherValue = otherValue == null ? Optional.empty() : otherValue; // the check of a block can leave it out
        }
    }

    public record Languages(AnswerSource source, String evidence,
                            @JsonPropertyDescription("English names, such as German")
                            List<String> languages,
                            @JsonPropertyDescription(SIDES) List<LanguagesSide> sides) implements Sourced {

        public Languages {
            sides = sides == null ? List.of() : sides; // the check of a block can leave them out
        }
    }

    public record LanguagesSide(@JsonPropertyDescription("All the mandatory languages, if this side is right") List<String> says,
                                @JsonPropertyDescription(SIDE) String evidence) {
    }

    /** No source, like the years: a required language is always written in the ad, or the list is empty. */
    public record ProgrammingLanguages(@JsonPropertyDescription("The sentence that asks for them, copied from the ad. Empty without languages")
                                       String sentence,
                                       List<RequiredLanguage> languages) {
    }

    public record RequiredLanguage(@JsonPropertyDescription("Without the version, such as Java") String name,
                                   @JsonPropertyDescription("Only if the ad asks for years of this language") Optional<Integer> minYears,
                                   @JsonPropertyDescription("True if the ad accepts another of the listed languages in its place") boolean oneIsEnough) {
    }

    public record Mode(AnswerSource source, String evidence, Optional<WorkMode> value,
                       @JsonPropertyDescription(SIDES) List<ModeSide> sides) implements Sourced {

        public Mode {
            sides = sides == null ? List.of() : sides; // the check of a block can leave them out
        }
    }

    public record ModeSide(WorkMode says, @JsonPropertyDescription(SIDE) String evidence) {
    }

    public record Contract(AnswerSource source, String evidence, Optional<ContractType> value) implements Sourced {
    }
}
