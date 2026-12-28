package io.github.luigiiorio.jobfinder.company;

/**
 * How much the app goes through at every sync.
 *
 * @param companies the companies whose openings were counted. One with two job boards is one
 * @param openings  everything on their job boards, before leaving any out. Null if there are no companies
 */
public record Scanned(long companies, Long openings) {
}
