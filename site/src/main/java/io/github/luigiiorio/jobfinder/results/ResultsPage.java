package io.github.luigiiorio.jobfinder.results;

import java.util.ArrayList;
import java.util.List;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * Everything on the results page. The jobs marked by the visitor are not here, and not in the numbers.
 *
 * @param days        only the jobs that are new in the last days, null for all
 * @param filtersInUse the same filters in words
 * @param cards       only the jobs of this page of the list
 * @param number      which page of the list this is, from 1
 * @param pages       how many there are, at least 1
 * @param shown       how many jobs pass, in all the pages. The same job in many places is one
 * @param beforeFilters how many jobs there would be without filters
 * @param justMarked  the job marked with the last click, null if none. It is still in the cards, to become one
 *                    line in its old place, and it is not counted
 */
record ResultsPage(Integer days, FilterSettings filters, List<String> filtersInUse, List<JobGroup> cards, int number, int pages,
                   long shown, long beforeFilters, HiddenJobs hidden, MarkedJob justMarked) {

    /** Stands for the pages left out of the numbers. */
    private static final int GAP = 0;

    /** The numbers to click: the first page, the last one and the ones around this. 1 0 5 6 7 0 80, where 0 is a gap. */
    public List<Integer> getNumbers() {
        List<Integer> numbers = new ArrayList<>();
        for (int page = 1; page <= pages; page++) {
            if (page == 1 || page == pages || Math.abs(page - number) <= 1) {
                numbers.add(page);
            } else if (numbers.getLast() != GAP) {
                numbers.add(GAP);
            }
        }
        return numbers;
    }

    /** Another page of the same list. It opens where the jobs start, not at the top of the site. */
    public String addressOf(int page) {
        return ListAddress.of(days, page).fragment("jobs").toUriString();
    }
}
