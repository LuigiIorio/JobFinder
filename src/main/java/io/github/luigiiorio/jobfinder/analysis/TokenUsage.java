package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** What Claude read and wrote. Claude bills it by the token: a token is a piece of a word. */
public record TokenUsage(long input, long cacheWrite, long cacheRead, long output) {

    static final TokenUsage NONE = new TokenUsage(0, 0, 0, 0);

    TokenUsage plus(TokenUsage other) {
        return new TokenUsage(input + other.input, cacheWrite + other.cacheWrite, cacheRead + other.cacheRead,
                output + other.output);
    }

    /** Prices of Opus 5.6 in dollars per million tokens (December 2026). Cached: the instructions, always the same. */
    BigDecimal dollars() {
        double millionths = input * 4.0 + cacheWrite * 5.0 + cacheRead * 0.20 + output * 20.0;
        return BigDecimal.valueOf(millionths / 1_000_000).setScale(4, RoundingMode.HALF_UP);
    }
}
