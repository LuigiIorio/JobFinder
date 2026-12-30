package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * Puts the place Claude found and the location field of the ad together. When the two do not agree, both are kept: the company wrote
 * both, and a place that is missing hides the job from who looks for it there. Not when the text says plainly where the job is: some
 * companies publish the ad in the cities where they look for people. Only "Remote (Germany)" takes something away.
 */
final class LocationField {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern PLACES = Pattern.compile("[;|/\\n]|\\bor\\b", FLAGS);
    private static final Pattern REMOTE = Pattern.compile("\\bremote\\b", FLAGS);
    /** With one of these the place is wider than a country. */
    private static final Pattern WIDE = Pattern.compile(
            "\\b(europe|european|eu|eea|emea|dach|nordics|benelux|cet|world|worldwide|global|globally|anywhere|international|countries)\\b", FLAGS);

    /** The text says plainly where one works: "relocation to Berlin", "this role is based in our Zurich office", "to hire someone in Italy",
     *  or a line that starts with "Based in Bordeaux". */
    private static final String THE_JOB_IS_IN = "(?:(?<!\\bno\\s)(?<!\\bwithout\\s)\\brelocat\\w*\\s+to\\s+(?:[\\w'-]+,?\\s+){0,2}"
            + "|\\b(?:role|position|job|vacancy)\\b[^,.!?\\n]{0,30}\\b(?:is|are)\\s+(?:[\\w-]+\\s+){0,3}based\\b[^.!?\\n]{0,60}"
            + "|\\b(?:role|position|job|vacancy)\\s+based\\s+in\\b[^.!?\\n]{0,60}"
            + "|(?<=\\n)[^\\w\\n]*based\\s+in\\s+(?:our\\s+|the\\s+)?"
            + "|\\b(?:hir(?:e|ing)(?:\\s+(?:someone|people|candidates|engineers))?|(?:candidates|people|applicants)\\s+(?:residing|based|living|located))"
            + "\\s+in\\b[^.!?\\n]{0,80})";
    /** "Candidates based in Europe, Warsaw is preferred" does not say one place. */
    private static final Pattern NOT_ONE_PLACE = Pattern.compile("\\b(?:europe|eu|eea|emea|world|worldwide|globally|anywhere)\\b", FLAGS);

    /** Other names of the countries, and of the cities the user can choose. The last one is a town, not Bergen. */
    private static final Map<String, String> OTHER_NAMES = Map.ofEntries(
            Map.entry("münchen", "Munich"), Map.entry("köln", "Cologne"), Map.entry("nürnberg", "Nuremberg"), Map.entry("hannover", "Hanover"),
            Map.entry("wien", "Vienna"), Map.entry("milano", "Milan"), Map.entry("roma", "Rome"), Map.entry("torino", "Turin"),
            Map.entry("lisboa", "Lisbon"), Map.entry("sevilla", "Seville"), Map.entry("praha", "Prague"), Map.entry("warszawa", "Warsaw"),
            Map.entry("cracow", "Krakow"), Map.entry("den haag", "The Hague"), Map.entry("göteborg", "Gothenburg"),
            Map.entry("københavn", "Copenhagen"), Map.entry("genève", "Geneva"), Map.entry("gent", "Ghent"), Map.entry("cluj", "Cluj-Napoca"),
            Map.entry("bruxelles", "Brussels"), Map.entry("brussel", "Brussels"), Map.entry("antwerpen", "Antwerp"), Map.entry("genf", "Geneva"),
            Map.entry("napoli", "Naples"), Map.entry("mailand", "Milan"), Map.entry("bucurești", "Bucharest"), Map.entry("frankfurt am main", "Frankfurt"),
            Map.entry("czech republic", "Czechia"), Map.entry("slovak republic", "Slovakia"), Map.entry("deutschland", "Germany"),
            Map.entry("österreich", "Austria"), Map.entry("schweiz", "Switzerland"), Map.entry("españa", "Spain"), Map.entry("polska", "Poland"),
            Map.entry("bergen op zoom", "Zoom"));

    private LocationField() {
    }

    /**
     * The sentence of Claude stays as the reason of the place, also when the field adds something. So a second run finds what the first
     * one found, and changes nothing.
     *
     * @return the same facts, if the location field has nothing to correct
     */
    static Facts correct(Facts facts, JobText text) {
        if (facts.countries().isEmpty()) {
            return facts; // the place is unknown, and a field that is not clear for Claude is not clear for us
        }
        String location = inEnglish(text.location());
        List<String> countries = new ArrayList<>(facts.countries());
        List<String> cities = new ArrayList<>(facts.cities());
        PLACES.splitAsStream(location).forEach(place -> add(place, countries, cities));
        if (countries.size() > facts.countries().size() || cities.size() > facts.cities().size()) {
            leaveOutWhatTheTextExcludes(facts, text, countries, cities);
        }
        if (isOnlyFor(location, countries, facts.origins().get(Fact.PLACE))) {
            countries.remove(AllowedCountries.ANYWHERE);
        }
        if (countries.equals(facts.countries()) && cities.equals(facts.cities())) {
            return facts;
        }
        return facts.withPlace(countries, cities);
    }

    /**
     * "Move to New Zealand", published in Munich: who looks for Munich must not find it. What the same sentence names stays: "based out of
     * our Bucharest or Timisoara office". If the text names only the country, the field can still say the city.
     */
    private static void leaveOutWhatTheTextExcludes(Facts facts, JobText text, List<String> countries, List<String> cities) {
        String ad = inEnglish(text.title() + "\n" + text.description());
        String aboutCities = sentencesThatPlace(facts.cities().stream().map(LocationField::inEnglish).toList(), ad);
        if (!aboutCities.isEmpty()) {
            cities.removeIf(city -> !facts.cities().contains(city) && !namesCity(aboutCities, city));
        }
        String aboutAll = aboutCities + "\n" + sentencesThatPlace(facts.countries().stream().filter(AllowedCountries.CODES::contains)
                .map(AllowedCountries::nameOf).toList(), ad);
        if (!aboutAll.isBlank()) {
            countries.removeIf(country -> !facts.countries().contains(country) && !names(aboutAll, AllowedCountries.nameOf(country))
                    && Cities.all().getOrDefault(country, List.of()).stream().noneMatch(city -> namesCity(aboutAll, city)));
            cities.removeIf(city -> !facts.cities().contains(city) && !countries.contains(Cities.countryOf(city)));
        }
    }

    /** The sentences that say plainly that the job is in one of these places, to their end. Empty if there are none. */
    private static String sentencesThatPlace(List<String> places, String ad) {
        if (places.isEmpty()) {
            return "";
        }
        String names = places.stream().map(Pattern::quote).collect(Collectors.joining("|"));
        return Pattern.compile(THE_JOB_IS_IN + "\\b(?:" + names + ")\\b[^.!?\\n]*", FLAGS).matcher(ad).results().map(MatchResult::group)
                .filter(sentence -> !NOT_ONE_PLACE.matcher(sentence).find()).collect(Collectors.joining("\n"));
    }

    /** One place of the field: its cities with their country, or only a country. */
    private static void add(String place, List<String> countries, List<String> cities) {
        if (LocationFilter.namesOutsidePlace(place)) {
            return;
        }
        // In "Madrid (remote)" one works from home, in Spain
        List<String> named = citiesIn(place).stream().filter(city -> !isAnotherOne(city, place, countries, cities)).toList();
        named.stream().filter(city -> !REMOTE.matcher(place).find() && !has(cities, city)).forEach(cities::add);
        Stream<String> ofTheCities = named.stream().map(Cities::countryOf);
        Stream<String> byName = AllowedCountries.CODES.stream().filter(country -> names(place, AllowedCountries.nameOf(country))).sorted();
        Stream.concat(ofTheCities, byName).distinct().filter(country -> !countries.contains(country)).forEach(countries::add);
    }

    /**
     * "CA - Valencia" is in California. For Claude, who read the whole ad, the job is in the United States, or this city is in another
     * country: then the name alone does not take the job to Spain.
     */
    private static boolean isAnotherOne(String city, String place, List<String> countries, List<String> cities) {
        String country = Cities.countryOf(city);
        List<String> known = countries.stream().filter(code -> !code.equals(AllowedCountries.ANYWHERE)).toList();
        return !known.isEmpty() && !known.contains(country) && !names(place, AllowedCountries.nameOf(country))
                && (has(cities, city) || known.contains("US"));
    }

    /** The cities the user can choose, wherever they are: "Berlin, Munich", "Germany - Berlin", "Headquarters (Eindhoven, Netherlands)". */
    private static List<String> citiesIn(String place) {
        String plain = Cities.plain(place);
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
    private static boolean isOnlyFor(String location, List<String> all, Origin origin) {
        List<String> countries = all.stream().filter(country -> !country.equals(AllowedCountries.ANYWHERE)).toList();
        return countries.size() < all.size() && !countries.isEmpty()
                && origin != null && !WIDE.matcher(origin.evidence()).find() && !WIDE.matcher(location).find()
                && Arrays.stream(PLACES.split(location)).allMatch(place -> REMOTE.matcher(place).find()
                        && countries.stream().anyMatch(country -> names(place, AllowedCountries.nameOf(country))));
    }

    private static boolean names(String text, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b", FLAGS).matcher(text).find();
    }

    /** Kraków is Krakow. */
    private static boolean namesCity(String text, String city) {
        return names(Cities.plain(text), Cities.plain(city));
    }

    private static boolean has(List<String> cities, String city) {
        return cities.stream().anyMatch(known -> Cities.same(inEnglish(known), city));
    }

    private static String inEnglish(String place) {
        String english = place.strip();
        for (Map.Entry<String, String> name : OTHER_NAMES.entrySet()) {
            // "Cluj-Napoca" is already the right one
            english = Pattern.compile("\\b" + Pattern.quote(name.getKey()) + "\\b(?!-Napoca)", FLAGS).matcher(english).replaceAll(name.getValue());
        }
        return english;
    }
}
