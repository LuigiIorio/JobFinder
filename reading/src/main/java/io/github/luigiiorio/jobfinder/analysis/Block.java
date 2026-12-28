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
 * @param maxDollars      a batch does not leave if, with each ad at its highest price, it could cost more than this
 * @param inABatch       how many Claude has now: it did not give the answers back yet
 * @param stopped         why it ended early, null if it did not
 */
public record Block(int number, State state, int ads, int toRead, int read, int failed, int gone,
                    BigDecimal expectedDollars, BigDecimal dollars, BigDecimal maxDollars, int inABatch, String stopped) {

    public enum State {
        /** It waits for the previous one, or for my command. */
        NOT_STARTED,
        /** Also after a restart of the app in the middle: it goes on by itself. */
        READING,
        /** The same command goes on from there. */
        STOPPED,
        TO_CHECK,
        TO_APPROVE,
        APPROVED
    }
}
