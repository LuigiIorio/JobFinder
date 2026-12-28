package io.github.luigiiorio.jobfinder.analysis;

/** Claude answered, but the answer cannot be used. It counts as a failed attempt for the posting. */
class UnusableAnswerException extends RuntimeException {

    UnusableAnswerException(String problem) {
        super(problem);
    }
}
