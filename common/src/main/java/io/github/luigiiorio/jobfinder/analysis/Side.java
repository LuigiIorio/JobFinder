package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One of the answers of an ad that contradicts itself. A fact with its sides has no value: nobody knows which one is right.
 *
 * @param onTheJobPage the company chose it in the form of its job page. False: the text says it
 */
public record Side(
        @Schema(description = "The answer, written as in the fact: one value, or the languages", example = "[\"HYBRID\"]") List<String> says,
        @Schema(description = "The words of the ad", example = "This is a fully remote role") String evidence,
        @Schema(example = "false") boolean onTheJobPage) {
}
