package io.github.luigiiorio.jobfinder.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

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

    private static final Pattern MORE_THAN_ONE = Pattern.compile("[/|;,&+]| (?i:or|and|und|oder|et|ou|e|o|y|i|en|of|och) ");

    /** @param place the one in the words of the job board, for its region: "Frankfurt, Brandenburg". Null if there is none */
    public static AdCities of(List<String> names, List<String> countries, String place) {
        Set<City> cities = new HashSet<>();
        boolean inDoubt = false;
        for (String name : names) {
            Found found = find(name, countries, place);
            // "Monaco di Baviera" is not in the country Monaco
            if (LocationFilter.namesOutsidePlace(name) && (found.city() == null || found.city().population() < 100_000)) {
                continue;
            }
            List<City> all = found.city() != null ? List.of(found.city()) : eachOf(name, countries);
            cities.addAll(all);
            inDoubt |= all.isEmpty() && (found.answer() == Answer.UNKNOWN || found.answer() == Answer.IN_DOUBT);
        }
        return new AdCities(Set.copyOf(cities), inDoubt);
    }

    /** "Milan" for "Milano". A part of a city keeps its name: "Kreuzberg" says more than "Berlin". */
    public static String inEnglish(String name, List<String> countries) {
        City city = find(name, countries, null).city();
        return city != null && CityFinder.isItsName(city, name) ? city.name() : name;
    }

    /** "Berlin/Munich", "Milano e Torino": the cities, if every part is one. */
    private static List<City> eachOf(String name, List<String> countries) {
        String[] parts = MORE_THAN_ONE.split(name);
        List<City> cities = parts.length < 2 ? List.of() : Arrays.stream(parts).map(part -> CityFinder.find(part, countries, null).city()).filter(Objects::nonNull).toList();
        return cities.size() == parts.length ? cities : List.of();
    }

    /** If the countries of the ad do not have the city, one of the two is wrong. Then the job is also in the list of the city, if it is a large one. */
    static Found find(String name, List<String> countries, String place) {
        Found found = CityFinder.find(name, countries, place);
        return found.answer() == Answer.UNKNOWN && countries.stream().allMatch(AllowedCountries::isAllowed)
                ? CityFinder.largeCity(name).map(city -> new Found(Answer.FOUND, city)).orElse(found) : found;
    }
}
