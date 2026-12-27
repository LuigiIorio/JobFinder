package io.github.luigiiorio.jobfinder.filter;

/** The filters of the v1, in the order in which they are shown. */
public enum FilterName {

    LOCATION("Location", "the city"),
    YEARS("Experience", "the years of experience"),
    LEVEL("Level", "the level"),
    LANGUAGES("Languages", "the languages"),
    RELOCATION("Relocation", "if you can move there for the job");

    private final String label;
    private final String missing;

    FilterName(String label, String missing) {
        this.label = label;
        this.missing = missing;
    }

    public String label() {
        return label;
    }

    /** What the ad does not say when the answer is UNKNOWN: "71 do not say the languages". */
    public String missing() {
        return missing;
    }
}
