package io.github.luigiiorio.jobfinder.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.city.CityFinder.Answer;
import io.github.luigiiorio.jobfinder.city.CityFinder.Found;
import io.github.luigiiorio.jobfinder.city.PlainName;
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

    /** Between two cities, never between a city and where it is. */
    private static final Pattern OTHER_CITY = Pattern.compile("[/|;&+]");
    /** The same, but they can also be in one name: "Son en Breugel", "Community of Madrid". */
    private static final Pattern OR = Pattern.compile(" (?iu:or|and|und|oder|et|ou|e|o|y|i|en|of|och|og|eller|tai|ja|lub|oraz|nebo|alebo|vagy|és|si|și|sau|arba|ir|või|un|vai|ali|in|или|и|ή|και) ");
    private static final Pattern BETWEEN_COMMAS = Pattern.compile("(?:(?! - )[^,()])+");
    /** Between two cities, but also in "Alcobendas, Madrid" and "Monza (MB)". */
    private static final Pattern MORE_WORDS = Pattern.compile("[,()]| - ");
    /** The longest true names are lists of offices. */
    private static final int LONGEST = 300;

    /** @param place the one in the words of the job board, for its region: "Frankfurt, Brandenburg". Null if there is none */
    public static AdCities of(List<String> names, List<String> countries, String place) {
        Set<City> cities = new HashSet<>();
        boolean inDoubt = false;
        for (String name : names) {
            List<String> parts = partsOf(name, countries);
            String whole = parts.size() < 2 ? place : place == null ? name : name + ";" + place;
            boolean countriesToo = parts.stream().filter(CityFinder::isACountry).count() > 1; // "Luxembourg / Germany / Belgium"
            for (String part : parts) {
                if (countriesToo && CityFinder.isACountry(part)) {
                    continue;
                }
                for (Found found : oneOrMore(part, countries, whole)) {
                    if (found.city() != null) {
                        cities.add(found.city());
                    }
                    inDoubt |= found.answer() == Answer.UNKNOWN || found.answer() == Answer.IN_DOUBT;
                }
            }
        }
        return new AdCities(Set.copyOf(cities), inDoubt);
    }

    /** "Milan" for "Milano". A part of a city keeps its name: "Kreuzberg" says more than "Berlin". */
    public static String inEnglish(String name, List<String> countries) {
        List<String> parts = partsOf(name, countries);
        List<City> cities = parts.stream().map(part -> find(part, countries, null).city()).toList();
        boolean allAreNames = IntStream.range(0, parts.size()).allMatch(i -> cities.get(i) != null && CityFinder.isItsName(cities.get(i), parts.get(i)));
        return allAreNames ? cities.stream().map(City::name).distinct().collect(Collectors.joining(", ")) : name;
    }

    /** The names in this one that are not in the list. */
    static List<String> unknownIn(String name, List<String> countries) {
        return partsOf(name, countries).stream().filter(part -> !LocationFilter.namesOutsidePlace(part) && find(part, countries, name).answer() == Answer.UNKNOWN).toList();
    }

    /** "Berlin/Munich" are two, "Bolzano/Bozen" is one. */
    private static List<String> partsOf(String name, List<String> countries) {
        String start = name.length() > LONGEST ? name.substring(0, LONGEST) : name;
        String oneByOne = BETWEEN_COMMAS.matcher(start).replaceAll(part -> Matcher.quoteReplacement(
                CityFinder.isOneName(part.group(), countries) ? part.group() : OR.matcher(part.group()).replaceAll(" ; ")));
        List<String> parts = Arrays.stream(OTHER_CITY.split(oneByOne)).map(String::strip).filter(part -> PlainName.of(part).length() > 1).toList();
        return parts.size() < 2 || CityFinder.isOneName(start, countries) ? List.of(name) : parts;
    }

    /** "Berlin, Munich": a name that is more than one city can still be a list of them. */
    private static List<Found> oneOrMore(String name, List<String> countries, String place) {
        Found found = find(name, countries, place);
        if (found.answer() != Answer.IN_DOUBT) {
            return isOutside(name, found, countries) ? List.of() : List.of(found);
        }
        List<Found> all = Arrays.stream(MORE_WORDS.split(name)).filter(part -> !PlainName.of(part).isEmpty())
                .flatMap(part -> Stream.of(find(part, countries, place)).filter(one -> !isOutside(part, one, countries))).toList();
        return all.stream().allMatch(one -> one.city() == null) ? List.of(found) : all;
    }

    /** "Monaco di Baviera" is not in the country Monaco, and Montana is also a city in Bulgaria. */
    private static boolean isOutside(String name, Found found, List<String> countries) {
        return LocationFilter.namesOutsidePlace(name) && (found.city() == null || found.city().population() < 100_000 && !countries.stream().allMatch(AllowedCountries::isAllowed));
    }

    /** If the countries of the ad do not have the city, one of the two is wrong. Then the job is also in the list of the city, if it is a large one. */
    static Found find(String name, List<String> countries, String place) {
        Found found = CityFinder.find(name, countries, place);
        return found.answer() == Answer.UNKNOWN && countries.stream().allMatch(AllowedCountries::isAllowed)
                ? CityFinder.largeCity(name).map(city -> new Found(Answer.FOUND, city)).orElse(found) : found;
    }
}
