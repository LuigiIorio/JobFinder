package io.github.luigiiorio.jobfinder.results;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import org.springframework.web.bind.annotation.BindParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * A point of the list. Everything that says where the visitor is stays in the address, and nothing in the memory of the site:
 * so "back" in the browser always returns to the same point, and a link can be sent to somebody.
 *
 * @param days   only the jobs that are new in the last days, null for all
 * @param number which page of the list, from 1. Null is the first
 * @param more   at the end there are also the jobs that do not say what the filters ask. Null is no
 * @param filters the filters of this tab: two tabs can look for different things. Null if the address does not say them
 */
record ListAddress(Integer days, @BindParam("page") Integer number, Boolean more, FilterSettings filters) {

    ListAddress {
        number = number == null ? 1 : number;
        more = more != null && more;
    }

    ListAddress with(FilterSettings others) {
        return new ListAddress(days, number, more, others);
    }

    public ListAddress page(int other) {
        return new ListAddress(days, other, more, filters);
    }

    /** From the first page, because the jobs are other ones. */
    public ListAddress period(Integer otherDays) {
        return new ListAddress(otherDays, null, more, filters);
    }

    public ListAddress more(boolean other) {
        return new ListAddress(days, number, other, filters);
    }

    /** From the first page, like above. The days stay. */
    public ListAddress inTheWholeCountry() {
        return new ListAddress(days, null, more, filters.inTheWholeCountry());
    }

    /** With an ad open next to the list. */
    String withJob(Long postingId) {
        return builder().queryParam("job", postingId).toUriString();
    }

    /** Right after a click on "Apply", "Hide" or "Hide all". */
    String withMarked(Collection<Long> postingIds) {
        return builder().queryParam("marked", postingIds.stream().map(Object::toString).collect(Collectors.joining(","))).toUriString();
    }

    @Override
    public String toString() {
        return builder().toUriString();
    }

    /** The same as the address, for the forms of the page. */
    public Map<String, String> getFields() {
        Map<String, String> fields = new LinkedHashMap<>(filters == null ? Map.of() : filters.asParameters());
        if (days != null) {
            fields.put("days", days.toString());
        }
        if (more) {
            fields.put("more", "true");
        }
        if (number > 1) {
            fields.put("page", number.toString());
        }
        return fields;
    }

    private UriComponentsBuilder builder() {
        UriComponentsBuilder address = UriComponentsBuilder.fromPath("/").encode();
        getFields().forEach(address::queryParam);
        return address;
    }
}
