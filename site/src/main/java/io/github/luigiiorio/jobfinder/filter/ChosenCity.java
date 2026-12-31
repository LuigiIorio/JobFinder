package io.github.luigiiorio.jobfinder.filter;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * How a city is written in the filters: in an address, in a browser, in an account. The main cities have their name, as they always had, so
 * the filters saved before the search of the cities still work. The others have their number: "Berlin,3182351".
 */
public final class ChosenCity {

    /** Read only when the first city is needed: it needs the list of all the cities. */
    private static final class Main {

        private static final Map<Integer, String> KEYS = Cities.all().entrySet().stream()
                .flatMap(country -> country.getValue().stream().map(name -> Map.entry(find(name, country.getKey()).id(), name)))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

        private static City find(String name, String country) {
            City city = CityFinder.find(name, List.of(country), null).city();
            if (city == null) {
                throw new IllegalStateException("The list of the cities does not know " + name);
            }
            return city;
        }
    }

    private ChosenCity() {
    }

    /** How the filters write this city. */
    public static String keyOf(City city) {
        String main = Main.KEYS.get(city.id());
        return main != null ? main : Integer.toString(city.id());
    }

    /** The right way to write it, also from the number of a main city. Null if it is not a city: anybody can write anything in an address. */
    static String readable(String key) {
        if (key == null || Cities.countryOf(key) != null) {
            return key;
        }
        return byNumber(key).map(ChosenCity::keyOf).orElse(null);
    }

    /** @param key one that is readable, like below */
    static String nameOf(String key) {
        return Cities.countryOf(key) != null ? key : byNumber(key).orElseThrow().name();
    }

    static String countryOf(String key) {
        String country = Cities.countryOf(key);
        return country != null ? country : CityFinder.countryOf(Integer.parseInt(key));
    }

    /** "Milan, Italy". */
    static String inFull(String key) {
        return Cities.countryOf(key) != null ? key + ", " + AllowedCountries.nameOf(Cities.countryOf(key)) : inFull(byNumber(key).orElseThrow());
    }

    /** With the region if another city of the country has the same name. Not for the main ones, that everybody knows. */
    public static String inFull(City city) {
        boolean clear = city.region() == null || Main.KEYS.containsKey(city.id()) || !CityFinder.hasANamesake(city);
        return city.name() + (clear ? "" : ", " + city.region()) + ", " + AllowedCountries.nameOf(city.country());
    }

    private static Optional<City> byNumber(String key) {
        return key.matches("\\d{1,9}") ? CityFinder.byId(Integer.parseInt(key)) : Optional.empty();
    }
}
