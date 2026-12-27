package io.github.luigiiorio.jobfinder.analysis;

/** Claude did not answer: it is down, there is no credit or no key. The posting did nothing wrong. */
class ClaudeUnavailableException extends RuntimeException {

    ClaudeUnavailableException(Throwable cause) {
        super(cause.getMessage(), cause);
    }
}
