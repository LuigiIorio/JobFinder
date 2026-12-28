package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * Everything on the results page. The jobs marked by the visitor are not here, and not in the numbers.
 *
 * @param days        only the jobs that are new in the last days, null for all
 * @param filtersInUse the same filters in words
 * @param beforeFilters how many jobs there would be without filters
 * @param waiting     postings never analyzed yet: they are not shown, only counted
 * @param needsReview postings the app cannot judge: only counted, until they have their own list
 * @param similar     by number of posting: the application for another ad with the same company and title
 * @param justMarked  the job marked with the last click, null if none. It is among the cards, to become one line in its old
 *                    place, and it is not counted
 */
record ResultsPage(Integer days, FilterSettings filters, List<String> filtersInUse, List<JobCard> cards, long beforeFilters, HiddenJobs hidden,
                   long waiting, long needsReview, Map<Long, MarkedJob> similar, MarkedJob justMarked) {

    /** How many jobs are shown. */
    public int getShown() {
        return cards.size() - (justMarked == null ? 0 : 1);
    }
}
