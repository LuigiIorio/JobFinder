package io.github.luigiiorio.jobfinder.results;

import java.util.Collection;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.web.bind.annotation.BindParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * A point of the list. Everything that says where the visitor is stays in the address, and nothing in the memory of the site:
 * so "back" in the browser always returns to the same point, and a link can be sent to somebody.
 *
 * @param days   only the jobs that are new in the last days, null for all
 * @param number which page of the list, from 1. Null is the first
 * @param more   at the end there are also the jobs that do not say what the filters ask. Null is no
 */
record ListAddress(Integer days, @BindParam("page") Integer number, Boolean more) {

    ListAddress {
        number = number == null ? 1 : number;
        more = more != null && more;
    }

    public ListAddress page(int other) {
        return new ListAddress(days, other, more);
    }

    /** From the first page, because the jobs are other ones. */
    public ListAddress period(Integer otherDays) {
        return new ListAddress(otherDays, null, more);
    }

    public ListAddress more(boolean other) {
        return new ListAddress(days, number, other);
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

    private UriComponentsBuilder builder() {
        return UriComponentsBuilder.fromPath("/").queryParamIfPresent("days", Optional.ofNullable(days))
                .queryParamIfPresent("more", Optional.of(more).filter(yes -> yes))
                .queryParamIfPresent("page", Optional.of(number).filter(page -> page > 1));
    }
}
