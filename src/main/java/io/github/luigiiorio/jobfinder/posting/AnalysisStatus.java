package io.github.luigiiorio.jobfinder.posting;

/** Did Claude read the current text of a posting? */
public enum AnalysisStatus {

    /** Not yet: it is only a matter of time. */
    WAITING,
    /** Yes, and its facts are saved. */
    DONE,
    /** Something is broken: every attempt failed. */
    FAILED
}
