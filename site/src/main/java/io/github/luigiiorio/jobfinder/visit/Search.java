package io.github.luigiiorio.jobfinder.visit;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;

/**
 * A list of jobs that a visitor asked for, by changing a filter. Each filter is counted on its own: which ones were together is not saved.
 *
 * @param filters all the ones of the list
 * @param chosen  the ones that were not there before this change
 * @param nothing the list has no jobs
 */
record Search(Set<Filter> filters, Set<Filter> chosen, boolean nothing) {

    private static final String WHERE = "where"; // only says if there are countries or cities
    private static final String CITIES = "cities";

    /** @param kind like "levels", as in the address of the list. The value too, like "JUNIOR", but a city has its name in full: "Milan, Italy" */
    record Filter(String kind, String value) {
    }

    /**
     * @param filters what is not among the choices of the page is already left out
     * @param chosen  like "levels:JUNIOR". The browser says it, so it counts only if it is among the filters
     * @return null if there are no filters: then nobody is looking for something
     */
    static Search of(FilterSettings filters, Collection<String> chosen, boolean nothing) {
        if (!filters.inUse()) {
            return null;
        }
        // In the address most cities are a number, which would say nothing to who reads the totals
        Map<String, String> cities = filters.citiesInFull();
        Map<String, Filter> all = filters.asParameters().entrySet().stream().filter(kind -> !kind.getKey().equals(WHERE))
                .flatMap(kind -> Arrays.stream(kind.getValue().split(",")).map(value -> Map.entry(kind.getKey() + ":" + value,
                        new Filter(kind.getKey(), kind.getKey().equals(CITIES) ? cities.get(value) : value))))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return new Search(Set.copyOf(all.values()), chosen.stream().filter(all::containsKey).map(all::get).collect(Collectors.toUnmodifiableSet()), nothing);
    }
}
