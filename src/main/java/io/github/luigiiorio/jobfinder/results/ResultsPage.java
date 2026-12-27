package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;

/**
 * Everything on the results page.
 *
 * @param days        only the jobs that are new in the last days, null for all
 * @param filtersInUse the same filters in words
 * @param beforeFilters how many jobs there would be without filters
 * @param waiting     postings never analyzed yet: they are not shown, only counted
 * @param needsReview postings the app cannot judge: only counted, until they have their own list
 */
record ResultsPage(Integer days, FilterSettings filters, List<String> filtersInUse, List<JobCard> cards, long beforeFilters, HiddenJobs hidden,
                   long waiting, long needsReview) {
}
