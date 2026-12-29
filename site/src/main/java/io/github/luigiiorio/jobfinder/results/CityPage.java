package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Where;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * The list of a city, on a page with an address of its own that a search engine can show: /jobs/berlin. It is the list of the home page,
 * with these filters already chosen.
 * Only the jobs in an office of the city, or hybrid: the remote ones are the same for every city of the country, so with them the pages
 * would be copies of each other. They are one click away.
 *
 * @param address the last part of the address
 * @param name    as in the filters
 */
record CityPage(String address, String name) {

    private static final List<CityPage> ALL = List.of(new CityPage("berlin", "Berlin"));

    static Optional<CityPage> at(String address) {
        return ALL.stream().filter(city -> city.address.equals(address)).findFirst();
    }

    FilterSettings there() {
        return filters(WorkMode.HYBRID, WorkMode.ONSITE);
    }

    FilterSettings remote() {
        return filters(WorkMode.REMOTE);
    }

    private FilterSettings filters(WorkMode... workModes) {
        return new FilterSettings(Where.CITIES, null, List.of(name), null, null, List.of(workModes), null);
    }
}
