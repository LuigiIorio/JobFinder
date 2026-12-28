package io.github.luigiiorio.jobfinder.savedjob;

/** What a user says about a job: one state at a time. New ones (interview, rejected...) need a migration too. */
public enum SavedJobStatus {

    APPLIED,
    /** Not interesting: it never comes back in the list. */
    HIDDEN;

    /** True for every state that comes from an application, so also for the future ones. */
    public boolean isApplication() {
        return this != HIDDEN;
    }
}
