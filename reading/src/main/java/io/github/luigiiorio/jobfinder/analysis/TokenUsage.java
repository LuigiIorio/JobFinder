package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * What Claude read and wrote. Claude bills it by the token: a token is a piece of a word.
 *
 * @param input      read at the full price
 * @param cacheWrite the instructions, the first time
 * @param cacheRead  the instructions, read again at a lower price
 * @param output     written by Claude
 */
public record TokenUsage(long input, long cacheWrite, long cacheRead, long output) {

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

    /** The same with the instructions remembered for one hour and not for 5 minutes: writing them costs twice the normal price. */
    BigDecimal dollarsWithLongMemory(ClaudeModel model) {
        return new TokenUsage(input + 2 * cacheWrite, 0, cacheRead, output).dollars(model);
    }

    /** In a batch everything costs half. The instructions are remembered for one hour. */
    BigDecimal dollarsInBatch(ClaudeModel model) {
        return dollarsWithLongMemory(model).divide(BigDecimal.TWO, 6, RoundingMode.HALF_UP);
    }
}
