package io.github.luigiiorio.jobfinder.analysis;

/** Claude did not answer: it is down, there is no credit or no key. The posting did nothing wrong. */
class ClaudeUnavailableException extends RuntimeException {

    private final boolean maybeArrived;
    private final boolean later;

    ClaudeUnavailableException(Throwable cause) {
        this(cause, false, false);
    }

    /**
     * @param maybeArrived the request left, and nobody knows if Claude got it: sending it again could mean paying twice
     * @param later        the same request can work later. False: something must change first, for example the credit or the key
     */
    ClaudeUnavailableException(Throwable cause, boolean maybeArrived, boolean later) {
        super(cause.getMessage(), cause);
        this.maybeArrived = maybeArrived;
        this.later = later;
    }

    boolean maybeArrived() {
        return maybeArrived;
    }

    boolean canWorkLater() {
        return later;
    }
}
