package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;

/**
 * A block of old postings as I see it.
 *
 * @param ads             how many are in it. Before the start: how many there would be now
 * @param toRead          how many are still to read
 * @param failed          the answer of Claude could not be used: they wait for another round
 * @param gone            closed before their turn came
 * @param expectedDollars what it should cost in all
 * @param maxDollars      it stops before spending more than this
 * @param stopped         why it ended early, null if it did not
 */
public record Block(int number, State state, int ads, int toRead, int read, int failed, int gone,
                    BigDecimal expectedDollars, BigDecimal dollars, BigDecimal maxDollars, String stopped) {

    public enum State {
        /** It waits for the previous one, or for my command. */
        NOT_STARTED,
        /** Also after a restart of the app in the middle: the same command goes on from there. */
        READING,
        /** The same command goes on from there. */
        STOPPED,
        TO_CHECK,
        TO_APPROVE,
        APPROVED
    }
}
