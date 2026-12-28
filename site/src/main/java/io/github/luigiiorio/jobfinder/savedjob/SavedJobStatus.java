package io.github.luigiiorio.jobfinder.savedjob;

/** What a user says about a job: one state at a time. Without one the job is available. */
public enum SavedJobStatus {

    APPLIED,
    /** Not interesting: it never comes back in the list. */
    HIDDEN;

    /** True when the job is marked because of an application. */
    public boolean isApplication() {
        return this != HIDDEN;
    }
}
