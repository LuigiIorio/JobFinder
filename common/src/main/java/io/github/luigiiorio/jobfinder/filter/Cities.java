package io.github.luigiiorio.jobfinder.filter;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * The cities the user can choose, with their country: a remote job in Spain can be done living in Madrid.
 * English names, like the ones the analysis saves.
 */
public final class Cities {

    private static final Map<String, List<String>> BY_COUNTRY = byCountry();

    private Cities() {
    }

    /** ISO code of the country -> its cities. */
    public static Map<String, List<String>> all() {
        return BY_COUNTRY;
    }

    /** The ISO code of its country, null if the city is not in the list. */
    public static String countryOf(String city) {
        return BY_COUNTRY.entrySet().stream().filter(country -> country.getValue().contains(city))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** Is it one of the cities the user can choose? */
    public static boolean contains(String city) {
        return BY_COUNTRY.values().stream().flatMap(List::stream).anyMatch(known -> same(known, city));
    }

    /** Kraków and Krakow are the same city. */
    public static boolean same(String city, String other) {
        return plain(city).equals(plain(other));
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
