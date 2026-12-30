package io.github.luigiiorio.jobfinder.results;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * Everything on the results page. The jobs marked by the visitor are not here, and not in the numbers.
 *
 * @param list         the page of the list that is open
 * @param cards        only the jobs of this page of the list
 * @param pages        how many pages there are, at least 1
 * @param shown        how many jobs pass, in all the pages. The same job in many places is one
 * @param inTheCity    how many of them are in the chosen city and how many are remote, null if there is nothing to tell apart
 * @param updatedToday the job pages of the companies were checked today
 * @param unsure       the jobs that do not say what the filters ask, null if there are none
 * @param open         the ad next to the list, null if the list is empty
 * @param justMarked   the jobs marked with the last click, by the number of their ad. They are still in the cards, to become one
 *                     line in their old place, and they are not counted
 */
record ResultsPage(ListAddress list, FilterSettings filters, List<JobGroup> cards, int pages, long shown, InTheCity inTheCity, boolean updatedToday,
                   Unsure unsure, AdPage open, Map<Long, MarkedJob> justMarked) {

    /**
     * The jobs that could be good, but their ad does not say something the visitor asked for.
     *
     * @param jobs      how many
     * @param facts     what is missing, in words
     * @param firstPage where they start, when they are in the list
     * @param firstCard the first of them among the cards of this page, -1 if none
     */
    record Unsure(long jobs, String facts, ListAddress firstPage, int firstCard) {
    }

    /**
     * @param name   "Leuven", or "these cities"
     * @param there  the jobs in an office there, hybrid, or that do not say it
     * @param remote the ones to do from there
     */
    record InTheCity(String name, long there, long remote) {
    }


    /** Stands for the pages left out of the numbers. */
    private static final int GAP = 0;

    /** The numbers to click: the first page, the last one and the ones around this. 1 0 5 6 7 0 80, where 0 is a gap. */
    public List<Integer> getNumbers() {
        List<Integer> numbers = new ArrayList<>();
        for (int page = 1; page <= pages; page++) {
            if (page == 1 || page == pages || Math.abs(page - list.number()) <= 1) {
                numbers.add(page);
            } else if (numbers.getLast() != GAP) {
                numbers.add(GAP);
            }
        }
        return numbers;
    }

    /** True if no job is surely in the chosen cities. Said once, on the first page. */
    public boolean isNoneInTheCities() {
        return shown == 0 && !filters.cities().isEmpty() && list.number() == 1;
    }

    /** "Augsburg", "Augsburg or Halle", "these cities". */
    public String getCitiesInWords() {
        return filters.cities().size() > 2 ? "these cities" : filters.placesInWords().replace(", ", " or ");
    }

    /** "all of Germany", "all of the Netherlands", "their whole countries". */
    public String getCountriesInWords() {
        FilterSettings wider = filters.inTheWholeCountry();
        return wider.countries().size() > 1 ? "their whole countries"
                : "all of " + (wider.countries().contains("NL") ? "the " : "") + wider.placesInWords();
    }

    /** True if this is the card of the open ad. */
    public boolean isOpen(JobGroup job) {
        return open != null && job.places().stream().anyMatch(place -> place.ad().id().equals(open.card().id()));
    }

    /** True if nothing is left of this job after the last click: every place it had here was marked. */
    public boolean isGone(JobGroup job) {
        return job.places().stream().allMatch(place -> justMarked.containsKey(place.ad().id()));
    }
}
