package io.github.luigiiorio.jobfinder.visit;

import java.util.Arrays;
import java.util.Collection;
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

    /** @param kind like "levels", as in the address of the list. The value too, like "JUNIOR" */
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
        Set<Filter> all = filters.asParameters().entrySet().stream().filter(kind -> !kind.getKey().equals(WHERE))
                .flatMap(kind -> Arrays.stream(kind.getValue().split(",")).map(value -> new Filter(kind.getKey(), value)))
                .collect(Collectors.toUnmodifiableSet());
        return new Search(all, all.stream().filter(filter -> chosen.contains(filter.kind() + ":" + filter.value()))
                .collect(Collectors.toUnmodifiableSet()), nothing);
    }
}
