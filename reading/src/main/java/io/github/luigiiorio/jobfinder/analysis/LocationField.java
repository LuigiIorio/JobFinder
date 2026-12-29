package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * Compares the place Claude found with the location field of the ad. When the two texts of an ad do not agree Claude trusts the
 * more precise one, and so it can lose a city that is only in the field, or let a sentence about the whole company win over
 * "Remote (Germany)". Only the clear cases are corrected: when in doubt the answer of Claude stays.
 */
final class LocationField {

    /** The longest sentence the site shows as the reason of a fact. */
    private static final int LONGEST_EVIDENCE = 200;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern PLACES = Pattern.compile("[;|/\\n]|\\bor\\b", FLAGS);
    private static final Pattern REMOTE = Pattern.compile("\\bremote\\b", FLAGS);
    private static final Pattern NOT_A_NAME = Pattern.compile("\\([^)]*\\)|\\b(office|hq|hub|hybrid|on-?site)\\b", FLAGS);
    /** The text itself says where the job is: "Location: Vienna (remote within Austria)". */
    private static final Pattern LOCATION_LINE = Pattern.compile("^\\W*(?:(?:job|work|office)\\s+)?locations?\\s*:\\s*(\\S.*)$", FLAGS | Pattern.MULTILINE);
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
        if (!saysWhere(text.description(), cities)) {
            addMissingCities(location, countries, cities);
        }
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
        return new Facts(facts.softwareDeveloper(), List.copyOf(countries), List.copyOf(cities), facts.minYears(), facts.seniority(),
                facts.requiredLanguages(), facts.residenceRequired(), facts.workMode(), facts.contractType(), facts.techStack(),
                facts.programmingLanguages(), origins);
    }

    /**
     * Has the text a line "Location: ..." with a city of Claude? Then the text is clear, and the field is often about all the jobs of
     * the company (SumUp and pplwise, 29 December 2026).
     */
    private static boolean saysWhere(String description, List<String> cities) {
        return LOCATION_LINE.matcher(description).results().anyMatch(line -> cities.stream().anyMatch(city -> names(line.group(1), city)));
    }

    /**
     * Only if Claude has at least one city of the field: otherwise the text is about another place, and there Claude is right to
     * trust it.
     */
    private static void addMissingCities(String location, List<String> countries, List<String> cities) {
        List<String> inTheField = PLACES.splitAsStream(location).map(LocationField::city).flatMap(Optional::stream).distinct().toList();
        if (inTheField.stream().noneMatch(city -> has(cities, city))) {
            return;
        }
        for (String city : inTheField) {
            if (!has(cities, city)) {
                cities.add(city);
                String country = Cities.countryOf(city);
                if (!countries.contains(country)) {
                    countries.add(country);
                }
            }
        }
    }

    /** The city of one place of the field, with its English name. Empty if we do not know it, or if one can only work from home there. */
    private static Optional<String> city(String place) {
        if (REMOTE.matcher(place).find() || LocationFilter.namesOutsidePlace(place)) {
            return Optional.empty();
        }
        String first = nameOf(NOT_A_NAME.matcher(place).replaceAll(" ").split(",")[0]);
        return Cities.all().entrySet().stream()
                .filter(country -> !AllowedCountries.nameOf(country.getKey()).equalsIgnoreCase(first)) // Luxembourg is also the country
                .filter(country -> isIn(country.getKey(), place))
                .flatMap(country -> country.getValue().stream()).filter(known -> Cities.same(known, first)).findFirst();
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
