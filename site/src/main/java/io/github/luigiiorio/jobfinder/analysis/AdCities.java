package io.github.luigiiorio.jobfinder.analysis;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.city.CityFinder.Answer;
import io.github.luigiiorio.jobfinder.city.CityFinder.Found;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * Which cities of the list an ad names, in whatever language. They are found again each time that the ads are read and not saved, so a better
 * list or rule is there at once for all the ads.
 *
 * @param cities  the ones that are surely right
 * @param inDoubt if there can be other ones: a name that the list does not know, or that more than one city has
 */
public record AdCities(Set<City> cities, boolean inDoubt) {

    /** @param place the one in the words of the job board, for its region: "Frankfurt, Brandenburg". Null if there is none */
    public static AdCities of(List<String> names, List<String> countries, String place) {
        Set<City> cities = new HashSet<>();
        boolean inDoubt = false;
        for (String name : names) {
            if (LocationFilter.namesOutsidePlace(name)) {
                continue;
            }
            Found found = find(name, countries, place);
            if (found.city() != null) {
                cities.add(found.city());
            }
            inDoubt |= found.answer() == Answer.UNKNOWN || found.answer() == Answer.IN_DOUBT;
        }
        return new AdCities(Set.copyOf(cities), inDoubt);
    }

    /** "Milan" for "Milano". A part of a city keeps its name: "Kreuzberg" says more than "Berlin". */
    public static String inEnglish(String name, List<String> countries) {
        City city = find(name, countries, null).city();
        return city != null && CityFinder.isItsName(city, name) ? city.name() : name;
    }

    /** If the countries of the ad do not have the city, one of the two is wrong. Then the job is also in the list of the city. */
    static Found find(String name, List<String> countries, String place) {
        Found found = CityFinder.find(name, countries, place);
        return found.answer() == Answer.UNKNOWN && countries.stream().allMatch(AllowedCountries::isAllowed)
                ? CityFinder.find(name, List.of(), place) : found;
    }
}
