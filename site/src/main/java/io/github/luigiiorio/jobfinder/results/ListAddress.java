package io.github.luigiiorio.jobfinder.results;

import java.util.Optional;

import org.springframework.web.util.UriComponentsBuilder;

/**
 * The address of a part of the list. Everything that says where the visitor is stays in the address, and nothing in the memory of
 * the site: so "back" in the browser always returns to the same point, and a link can be shared.
 */
final class ListAddress {

    private ListAddress() {
    }

    /**
     * @param days   the period, null for all
     * @param number the page, null or 1 for the first one
     */
    static UriComponentsBuilder of(Integer days, Integer number) {
        return UriComponentsBuilder.fromPath("/").queryParamIfPresent("days", Optional.ofNullable(days))
                .queryParamIfPresent("page", Optional.ofNullable(number).filter(page -> page > 1));
    }
}
