package io.github.luigiiorio.jobfinder.results;

import java.util.List;

/**
 * Everything on the results page.
 *
 * @param days        only the jobs that are new in the last days, null for all
 * @param waiting     postings never analyzed yet: they are not shown, only counted
 * @param needsReview postings the app cannot judge: only counted, until they have their own list
 */
record ResultsPage(Integer days, List<JobCard> cards, long waiting, long needsReview) {
}
