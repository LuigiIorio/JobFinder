package io.github.luigiiorio.jobfinder.message;

/** Where the messages go. The names of the topics and of the groups start with "jobfinder.": the key of Confluent can use only those. */
public final class Topics {

    /** From the collection to the site. */
    public static final String COMPANIES = "jobfinder.companies";
    /** From the collection to the reading and to the site. */
    public static final String POSTINGS = "jobfinder.postings";
    /** From the reading to the site. */
    public static final String READINGS = "jobfinder.readings";

    private Topics() {
    }
}
