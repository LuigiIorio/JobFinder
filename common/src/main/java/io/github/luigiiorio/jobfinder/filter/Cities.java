package io.github.luigiiorio.jobfinder.filter;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * The cities the user can choose, with their country: a remote job in Spain can be done living in Madrid.
 * English names, like the ones the analysis saves.
 */
public final class Cities {

    /** The names that an ad can use for them, in small letters. The analysis should save the English one, but some ads have these. */
    public static final Map<String, String> OTHER_NAMES = Map.ofEntries(
            Map.entry("münchen", "Munich"), Map.entry("köln", "Cologne"), Map.entry("nürnberg", "Nuremberg"), Map.entry("hannover", "Hanover"),
            Map.entry("wien", "Vienna"), Map.entry("milano", "Milan"), Map.entry("roma", "Rome"), Map.entry("torino", "Turin"),
            Map.entry("lisboa", "Lisbon"), Map.entry("sevilla", "Seville"), Map.entry("praha", "Prague"), Map.entry("warszawa", "Warsaw"),
            Map.entry("cracow", "Krakow"), Map.entry("den haag", "The Hague"), Map.entry("göteborg", "Gothenburg"),
            Map.entry("københavn", "Copenhagen"), Map.entry("genève", "Geneva"), Map.entry("gent", "Ghent"), Map.entry("cluj", "Cluj-Napoca"),
            Map.entry("bruxelles", "Brussels"), Map.entry("brussel", "Brussels"), Map.entry("antwerpen", "Antwerp"), Map.entry("genf", "Geneva"),
            Map.entry("napoli", "Naples"), Map.entry("mailand", "Milan"), Map.entry("bucurești", "Bucharest"), Map.entry("frankfurt am main", "Frankfurt"));

    private static final Map<String, String> PLAIN_OTHER_NAMES = OTHER_NAMES.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(name -> plain(name.getKey()), name -> plain(name.getValue())));

    private static final Map<String, List<String>> BY_COUNTRY = byCountry();
    // A page of the site asks these for every ad and every chosen city: looking through the list each time made it slow
    private static final Map<String, String> COUNTRY_OF = BY_COUNTRY.entrySet().stream()
            .flatMap(country -> country.getValue().stream().map(city -> Map.entry(city, country.getKey())))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    private static final Map<String, String> BY_PLAIN_NAME = COUNTRY_OF.keySet().stream()
            .collect(Collectors.toUnmodifiableMap(Cities::plain, city -> city));

    private Cities() {
    }

    /** ISO code of the country -> its cities. */
    public static Map<String, List<String>> all() {
        return BY_COUNTRY;
    }

    /** The ISO code of its country, null if the city is not in the list. */
    public static String countryOf(String city) {
        return COUNTRY_OF.get(city);
    }

    /** "Kraków" and "Cracow" are the "Krakow" of the list. Null if the city is not there. */
    public static String inTheList(String city) {
        return BY_PLAIN_NAME.get(oneName(city));
    }

    /** Is it one of the cities the user can choose? */
    public static boolean contains(String city) {
        return inTheList(city) != null;
    }

    /** Kraków, Krakow and Cracow are the same city. */
    public static boolean same(String city, String other) {
        return oneName(city).equals(oneName(other));
    }

    private static String oneName(String city) {
        String plain = plain(city);
        return PLAIN_OTHER_NAMES.getOrDefault(plain, plain);
    }

    /** Small letters without accents: "Kraków" is "krakow". */
    public static String plain(String city) {
        return Normalizer.normalize(city, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('ł', 'l').replace('Ł', 'L').replace('ø', 'o').strip().toLowerCase(Locale.ROOT);
    }

    private static Map<String, List<String>> byCountry() {
        Map<String, List<String>> cities = new LinkedHashMap<>();
        cities.put("AT", List.of("Graz", "Linz", "Vienna"));
        cities.put("BE", List.of("Antwerp", "Brussels", "Ghent", "Leuven"));
        cities.put("BG", List.of("Sofia"));
        cities.put("HR", List.of("Zagreb"));
        cities.put("CY", List.of("Limassol", "Nicosia"));
        cities.put("CZ", List.of("Brno", "Prague"));
        cities.put("DK", List.of("Aarhus", "Copenhagen"));
        cities.put("EE", List.of("Tallinn", "Tartu"));
        cities.put("FI", List.of("Espoo", "Helsinki", "Oulu", "Tampere"));
        cities.put("FR", List.of("Bordeaux", "Grenoble", "Lille", "Lyon", "Marseille", "Montpellier", "Nantes", "Paris",
                "Rennes", "Toulouse"));
        cities.put("DE", List.of("Berlin", "Bonn", "Cologne", "Dresden", "Düsseldorf", "Frankfurt", "Hamburg", "Hanover",
                "Karlsruhe", "Leipzig", "Munich", "Nuremberg", "Stuttgart"));
        cities.put("GR", List.of("Athens", "Thessaloniki"));
        cities.put("HU", List.of("Budapest"));
        cities.put("IS", List.of("Reykjavik"));
        cities.put("IE", List.of("Cork", "Dublin", "Galway", "Limerick"));
        cities.put("IT", List.of("Bologna", "Milan", "Naples", "Rome", "Turin"));
        cities.put("LV", List.of("Riga"));
        cities.put("LT", List.of("Kaunas", "Vilnius"));
        cities.put("LU", List.of("Luxembourg"));
        cities.put("MT", List.of("Valletta"));
        cities.put("NL", List.of("Amsterdam", "Delft", "Eindhoven", "Rotterdam", "The Hague", "Utrecht"));
        cities.put("NO", List.of("Bergen", "Oslo", "Trondheim"));
        cities.put("PL", List.of("Gdansk", "Katowice", "Krakow", "Lodz", "Poznan", "Warsaw", "Wroclaw"));
        cities.put("PT", List.of("Braga", "Coimbra", "Lisbon", "Porto"));
        cities.put("RO", List.of("Bucharest", "Cluj-Napoca", "Iasi", "Timisoara"));
        cities.put("SK", List.of("Bratislava"));
        cities.put("SI", List.of("Ljubljana"));
        cities.put("ES", List.of("Barcelona", "Bilbao", "Madrid", "Malaga", "Seville", "Valencia"));
        cities.put("SE", List.of("Gothenburg", "Malmo", "Stockholm"));
        cities.put("CH", List.of("Basel", "Bern", "Geneva", "Lausanne", "Zug", "Zurich"));
        if (!AllowedCountries.CODES.containsAll(cities.keySet())) {
            throw new IllegalStateException("A city is outside the allowed countries");
        }
        return cities;
    }
}
