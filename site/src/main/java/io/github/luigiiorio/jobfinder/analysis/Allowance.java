package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;

/** Says how much a round can still spend, and hears what happens to every posting. */
interface Allowance {

    /** Why nothing more can be read, null if there is still room. */
    String reached();

    /** Claude answered: it is paid, even if the answer cannot be used. */
    void paid(TokenUsage usage);

    /** An answer nobody could read does not say its cost: it counts as an expensive one. */
    default BigDecimal costOf(TokenUsage usage, ClaudeModel model) {
        return usage.equals(TokenUsage.NONE) ? QualityReader.AN_EXPENSIVE_READING : usage.dollars(model);
    }

    default void tried(Long postingId, Outcome outcome) {
        // the normal rounds have nothing to write down
    }

    enum Outcome {
        /** Its facts are saved. */
        READ,
        /** The answer could not be used: it waits for another round. */
        FAILED,
        /** Closed in the meantime: nobody needs it. */
        GONE,
        /** Claude did not answer: nothing paid, and it is still to read. */
        NO_ANSWER
    }
}
