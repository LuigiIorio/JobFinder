package io.github.luigiiorio.jobfinder.analysis;

import io.swagger.v3.oas.annotations.media.Schema;

/** A programming language the candidate must know. It is only shown: no filter uses it. */
public record ProgrammingLanguage(
        @Schema(example = "Java") String name,
        @Schema(description = "The years asked for this language, null if the ad does not say them", example = "3") Integer minYears,
        @Schema(description = "True: of all the languages with true, one is enough", example = "false") boolean oneIsEnough) {
}
