package io.github.luigiiorio.jobfinder.analysis;

/** What happened to a posting of a block. */
enum Outcome {
    /** Its facts are saved. */
    READ,
    /** No answer about it could be used. */
    FAILED,
    /** Closed in the meantime: nobody needs it. */
    GONE
}
