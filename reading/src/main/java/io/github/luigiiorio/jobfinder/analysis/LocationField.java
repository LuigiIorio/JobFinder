package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * Puts the place Claude found and the location field of the ad together. When the two do not agree, both are kept: the company wrote
 * both, and a place that is missing hides the job from who looks for it there. Only "Remote (Germany)" takes something away.
 */
final class LocationField {

    /** The longest sentence the site shows as the reason of a fact. */
    private static final int LONGEST_EVIDENCE = 200;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern PLACES = Pattern.compile("[;|/\\n]|\\bor\\b", FLAGS);
    private static final Pattern REMOTE = Pattern.compile("\\bremote\\b", FLAGS);
    /** With one of these the place is wider than a country. */
    private static final Pattern WIDE = Pattern.compile(
            "\\b(europe|european|eu|eea|emea|dach|nordics|benelux|cet|world|worldwide|global|globally|anywhere|international|countries)\\b", FLAGS);

    /** Other names of the cities the user can choose. */
    private static final Map<String, String> OTHER_NAMES = Map.ofEntries(
            Map.entry("münchen", "Munich"), Map.entry("köln", "Cologne"), Map.entry("nürnberg", "Nuremberg"), Map.entry("hannover", "Hanover"),
            Map.entry("wien", "Vienna"), Map.entry("milano", "Milan"), Map.entry("roma", "Rome"), Map.entry("torino", "Turin"),
            Map.entry("lisboa", "Lisbon"), Map.entry("sevilla", "Seville"), Map.entry("praha", "Prague"), Map.entry("warszawa", "Warsaw"),
            Map.entry("cracow", "Krakow"), Map.entry("den haag", "The Hague"), Map.entry("göteborg", "Gothenburg"),
            Map.entry("københavn", "Copenhagen"), Map.entry("genève", "Geneva"), Map.entry("gent", "Ghent"), Map.entry("cluj", "Cluj-Napoca"));

    private LocationField() {
    }

    /** @return the same facts, if the location field has nothing to correct */
    static Facts correct(Facts facts, JobText text) {
        if (facts.countries().isEmpty()) {
            return facts; // the place is unknown, and a field that is not clear for Claude is not clear for us
        }
        String location = text.location();
        List<String> countries = new ArrayList<>(facts.countries());
        List<String> cities = new ArrayList<>(facts.cities());
        PLACES.splitAsStream(location).forEach(place -> add(place, countries, cities));
        if (isOnlyFor(location, facts)) {
            countries.remove(AllowedCountries.ANYWHERE);
        }
        if (countries.equals(facts.countries()) && cities.equals(facts.cities())) {
            return facts;
        }
        Map<Fact, Origin> origins = new EnumMap<>(Fact.class);
        origins.putAll(facts.origins());
        if (location.strip().length() <= LONGEST_EVIDENCE) {
            origins.put(Fact.PLACE, new Origin(Origin.Source.STATED, location.strip()));
        }
        return facts.withPlace(countries, cities, origins);
    }

    /** One place of the field: its cities with their country, or only a country. */
    private static void add(String place, List<String> countries, List<String> cities) {
        if (LocationFilter.namesOutsidePlace(place)) {
            return;
        }
        // In "Madrid (remote)" one works from home, in Spain
        List<String> named = citiesIn(place);
        named.stream().filter(city -> !REMOTE.matcher(place).find() && !has(cities, city)).forEach(cities::add);
        Stream<String> ofTheCities = named.stream().map(Cities::countryOf);
        Stream<String> byName = AllowedCountries.CODES.stream().filter(country -> names(place, AllowedCountries.nameOf(country))).sorted();
        Stream.concat(ofTheCities, byName).distinct().filter(country -> !countries.contains(country)).forEach(countries::add);
    }

    /** The cities the user can choose, wherever they are: "Berlin, Munich", "Germany - Berlin", "Headquarters (Eindhoven, Netherlands)". */
    private static List<String> citiesIn(String place) {
        String english = place;
        for (Map.Entry<String, String> name : OTHER_NAMES.entrySet()) {
            english = Pattern.compile("\\b" + Pattern.quote(name.getKey()) + "\\b", FLAGS).matcher(english).replaceAll(name.getValue());
        }
        String plain = Cities.plain(english);
        return Cities.all().entrySet().stream()
                .filter(country -> isIn(country.getKey(), place))
                .flatMap(country -> country.getValue().stream()
                        .filter(city -> !AllowedCountries.nameOf(country.getKey()).equals(city) || place.strip().toLowerCase(Locale.ROOT).startsWith("luxembourg,")))
                .filter(city -> names(plain, Cities.plain(city))).toList();
    }

    /** "Valencia, Venezuela" is not in Spain: after the comma there can only be a region we do not know, or the right country. */
    private static boolean isIn(String country, String place) {
        return AllowedCountries.CODES.stream().filter(other -> !other.equals(country))
                .noneMatch(other -> names(place, AllowedCountries.nameOf(other)));
    }

    /**
     * "Remote (Germany)": one works from home, but only there. If the sentence of Claude does not speak of Europe or of the world,
     * "choose where you live" is not enough to say that it can be done from anywhere.
     */
    private static boolean isOnlyFor(String location, Facts facts) {
        Origin origin = facts.origins().get(Fact.PLACE);
        List<String> countries = facts.countries().stream().filter(country -> !country.equals(AllowedCountries.ANYWHERE)).toList();
        return countries.size() < facts.countries().size() && !countries.isEmpty()
                && origin != null && !WIDE.matcher(origin.evidence()).find() && !WIDE.matcher(location).find()
                && Arrays.stream(PLACES.split(location)).allMatch(place -> REMOTE.matcher(place).find()
                        && countries.stream().anyMatch(country -> names(place, AllowedCountries.nameOf(country))));
    }

    private static boolean names(String text, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b", FLAGS).matcher(text).find();
    }

    private static boolean has(List<String> cities, String city) {
        return cities.stream().anyMatch(known -> Cities.same(nameOf(known), city));
    }

    private static String nameOf(String city) {
        String name = city.strip();
        return OTHER_NAMES.getOrDefault(name.toLowerCase(Locale.ROOT), name);
    }
}
