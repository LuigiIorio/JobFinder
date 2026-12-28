package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * Everything on the results page. The jobs marked by the visitor are not here, and not in the numbers.
 *
 * @param days        only the jobs that are new in the last days, null for all
 * @param filtersInUse the same filters in words
 * @param shown       how many jobs are shown. The same job in many places is one
 * @param beforeFilters how many jobs there would be without filters
 * @param justMarked  the job marked with the last click, null if none. It is still in the cards, to become one
 *                    line in its old place, and it is not counted
 */
record ResultsPage(Integer days, FilterSettings filters, List<String> filtersInUse, List<JobGroup> cards, long shown, long beforeFilters,
                   HiddenJobs hidden, MarkedJob justMarked) {
}
