package io.github.luigiiorio.jobfinder.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.city.CityFinder.Answer;
import io.github.luigiiorio.jobfinder.city.CityFinder.Found;
import io.github.luigiiorio.jobfinder.city.CityFinder.Part;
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
    private static final Pattern OTHER_CITY = Pattern.compile("[|;&+]|" + CityFinder.A_SLASH);
    /** The same, but they can also be in one name: "Son en Breugel", "Community of Madrid". */
    private static final Pattern OR = Pattern.compile(" (?iu:or|and|und|oder|et|ou|e|o|y|i|oppure|bzw|sowie|en|of|och|og|eller|tai|ja|lub|oraz|nebo|alebo|vagy|és|si|și|sau|arba|ir|või|un|vai|ali|ili|in|или|и|ή|και) ");
    private static final Pattern AND_OR = Pattern.compile(" (?iu:und/oder|and/or|e/o|y/o|et/ou|en/of|i/lub|og/eller|och/eller) ");
    private static final Pattern BETWEEN_COMMAS = Pattern.compile("(?:(?! - )[^,()/|;&+])+");
    /** "St. Veit/Glan, Kärnten": with its state after it the whole text is not a name of the list. */
    private static final Pattern WITH_A_SLASH = Pattern.compile("(?:(?! - )[^,()/|;&+])+/(?:(?! - )[^,()/|;&+])+");
    /** The longest true names are lists of offices. */
    private static final int LONGEST = 300;

    /** The ads are read again after each change, and most of them are the same as before. */
    private static final Map<Asked, AdCities> FOUND = new ConcurrentHashMap<>();
    private static final int MOST_FOUND = 50_000;

    private record Asked(List<String> names, List<String> countries, String place) {
    }

    /** @param place the one in the words of the job board, for its region: "Frankfurt, Brandenburg". Null if there is none */
    public static AdCities of(List<String> names, List<String> countries, String place) {
        if (FOUND.size() >= MOST_FOUND) {
            FOUND.clear();
        }
        return FOUND.computeIfAbsent(new Asked(List.copyOf(names), List.copyOf(countries), place), asked -> look(asked.names(), asked.countries(), asked.place()));
    }

    private static AdCities look(List<String> names, List<String> countries, String place) {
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
        String start = CityFinder.withTheUsualSigns(name.length() > LONGEST ? name.substring(0, LONGEST) : name);
        String oneByOne = BETWEEN_COMMAS.matcher(AND_OR.matcher(start).replaceAll(" ; ")).replaceAll(part -> Matcher.quoteReplacement(
                CityFinder.isOneName(part.group(), countries) ? part.group() : withoutTheOr(part.group(), countries)));
        String withoutASlash = WITH_A_SLASH.matcher(oneByOne).replaceAll(part -> Matcher.quoteReplacement(
                CityFinder.isOneName(part.group(), countries) ? part.group().replace('/', ' ') : part.group()));
        List<String> parts = Arrays.stream(OTHER_CITY.split(withoutASlash)).map(String::strip).filter(part -> PlainName.of(part).length() > 1).toList();
        return parts.size() < 2 || CityFinder.isOneName(start, countries) ? List.of(start) : parts;
    }

    /** "Gravina in Puglia e Altamura" as "Gravina in Puglia ; Altamura". */
    private static String withoutTheOr(String text, List<String> countries) {
        return OR.matcher(text).replaceAll(or -> CityFinder.isInsideAName(text, or.start(), or.end(), countries) ? Matcher.quoteReplacement(or.group()) : " ; ");
    }

    /** "Berlin, Munich": a name can be a list of them. If the countries of the ad have none, one of the two is wrong, and a large city is known anyway. */
    private static List<Found> oneOrMore(String name, List<String> countries, String place) {
        List<Part> parts = CityFinder.parts(name, countries, place);
        if (parts.size() == 1) {
            Found found = find(name, countries, place);
            return isOutside(name, found, countries) ? List.of() : List.of(found);
        }
        return parts.stream().filter(part -> !isOutside(part.name(), part.found(), countries)).map(Part::found).toList();
    }

    /** "Monaco di Baviera" is not in the country Monaco, and Montana is also a city in Bulgaria. */
    private static boolean isOutside(String name, Found found, List<String> countries) {
        boolean onlyOurs = countries.stream().allMatch(AllowedCountries::isAllowed);
        boolean noneOfOurs = found.city() == null && (found.answer() != Answer.IN_DOUBT || !onlyOurs); // "Newcastle, Dublin"
        return LocationFilter.namesOutsidePlace(name) && (noneOfOurs || found.city() != null && found.city().population() < 100_000 && !onlyOurs);
    }

    /** If the countries of the ad do not have the city, one of the two is wrong. Then the job is also in the list of the city, if it is a large one. */
    static Found find(String name, List<String> countries, String place) {
        Found found = CityFinder.find(name, countries, place);
        return found.answer() == Answer.UNKNOWN && countries.stream().allMatch(AllowedCountries::isAllowed)
                ? CityFinder.largeCity(name).map(city -> new Found(Answer.FOUND, city)).orElse(found) : found;
    }
}
