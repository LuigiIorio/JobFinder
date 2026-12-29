package io.github.luigiiorio.jobfinder.company;

/** The job board system a company uses to publish its postings. */
public enum AtsType {
    GREENHOUSE,
    LEVER,
    /** The same Lever on its European server: other companies, another address. */
    LEVER_EUROPE,
    ASHBY,
    /** Its companies have no list of jobs for programs: their pages are read, one for each job. */
    TEAMTAILOR,
    PERSONIO
}
