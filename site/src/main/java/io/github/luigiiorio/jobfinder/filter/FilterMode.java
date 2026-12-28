package io.github.luigiiorio.jobfinder.filter;

/** What a filter does with a posting. In both strict and weak mode a posting that says the opposite is hidden. */
public enum FilterMode {
    /** The posting must say it: if it says nothing it is hidden, and the page counts it. */
    STRICT,
    /** A posting that says nothing passes. */
    WEAK,
    /** The filter is not used. */
    OFF
}
