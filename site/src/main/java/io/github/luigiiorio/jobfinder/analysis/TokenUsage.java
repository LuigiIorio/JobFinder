package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;

import io.swagger.v3.oas.annotations.media.Schema;

/** What Claude read and wrote. Claude bills it by the token: a token is a piece of a word. */
public record TokenUsage(
        @Schema(description = "Read at the full price", example = "38500") long input,
        @Schema(description = "The instructions, the first time", example = "2400") long cacheWrite,
        @Schema(description = "The instructions, read again at a lower price", example = "40800") long cacheRead,
        @Schema(description = "Written by Claude", example = "8392") long output) {

    static final TokenUsage NONE = new TokenUsage(0, 0, 0, 0);

    TokenUsage plus(TokenUsage other) {
        return new TokenUsage(input + other.input, cacheWrite + other.cacheWrite, cacheRead + other.cacheRead,
                output + other.output);
    }

    /** Six decimals: one posting read by Haiku costs less than a tenth of a cent. */
    BigDecimal dollars(ClaudeModel model) {
        double millionths = input * model.input + cacheWrite * model.cacheWrite + cacheRead * model.cacheRead
                + output * model.output;
        return BigDecimal.valueOf(millionths / 1_000_000).setScale(6, RoundingMode.HALF_UP);
    }
}
