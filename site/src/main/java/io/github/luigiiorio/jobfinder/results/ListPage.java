package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Where;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * A list with an address of its own, that a search engine can show: /jobs/berlin. It is the list of the home page, with some filters
 * already chosen. Which ones exist and why: docs/02-requirements.md (R25). They are in sitemap.xml too.
 *
 * @param address the last part of the address
 * @param name    short, for the page with all of them
 * @param note    the line under the title: what the title does not say
 * @param remote  the jobs left out because they are remote, null if none are
 */
record ListPage(String address, String name, String title, String note, FilterSettings filters, FilterSettings remote) {

    /** With fewer jobs a page is of little use, and search engines are asked not to show it. */
    static final int FEW_JOBS = 10;

    /** The cities that had at least 20 jobs in an office or hybrid on 29 December 2026. */
    static final List<ListPage> CITIES = Stream.of("Amsterdam", "Barcelona", "Berlin", "Bucharest", "Budapest", "Dublin", "Krakow", "Lisbon", "Madrid",
            "Milan", "Munich", "Paris", "Prague", "Sofia", "Stockholm", "Warsaw", "Zurich").map(ListPage::city).toList();

    static final List<ListPage> OTHERS = List.of(
            new ListPage("germany-in-english", "Germany, in English", "Developer jobs in Germany for English speakers",
                    "German is not required. The remote jobs you can do from there are here too.",
                    new FilterSettings(Where.COUNTRIES, List.of("DE"), null, null, List.of("English"), null, null), null),
            new ListPage("junior", "Junior, in English", "Junior developer jobs in Europe for English speakers",
                    "The level comes from the whole ad, not just from the title.",
                    new FilterSettings(null, null, null, List.of(Seniority.JUNIOR), List.of("English"), null, null), null),
            new ListPage("relocation", "Open to relocation", "Developer jobs in Europe open to relocation",
                    "You don't need to live there already. When the ad doesn't say it clearly, it is estimated by AI.",
                    new FilterSettings(null, null, null, null, null, null, List.of(Relocation.OPEN_TO_RELOCATION)), null));

    static Optional<ListPage> at(String address) {
        return Stream.concat(CITIES.stream(), OTHERS.stream()).filter(page -> page.address.equals(address)).findFirst();
    }

    /**
     * Only the jobs in an office of the city, or hybrid: the remote ones are the same for every city of the country, so with them the pages
     * would be copies of each other. They are one click away.
     */
    private static ListPage city(String city) {
        return new ListPage(city.toLowerCase(Locale.ROOT), city, "Developer jobs in " + city, "In the office or hybrid.",
                in(city, WorkMode.HYBRID, WorkMode.ONSITE), in(city, WorkMode.REMOTE));
    }

    private static FilterSettings in(String city, WorkMode... workModes) {
        return new FilterSettings(Where.CITIES, null, List.of(city), null, null, List.of(workModes), null);
    }
}
