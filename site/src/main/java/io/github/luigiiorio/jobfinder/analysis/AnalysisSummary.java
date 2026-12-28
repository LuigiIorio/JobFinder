package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** What happened in one round. */
public record AnalysisSummary(
        @Schema(example = "claude-opus-5-6") String model,
        @Schema(description = "Ads read, with their facts saved", example = "18") int analyzed,
        @Schema(description = "The same text was already read, so its facts were copied for free", example = "2") int reused,
        @Schema(description = "Claude's answer could not be used", example = "0") int failed,
        @Schema(description = "Claude did not answer", example = "0") int noAnswer,
        @Schema(description = "Why the round ended early. Null if it did not", types = {"string", "null"}, example = "null")
        String stopped,
        TokenUsage tokens,
        @Schema(description = "What the round cost", example = "0.342000") BigDecimal dollars) {
}
