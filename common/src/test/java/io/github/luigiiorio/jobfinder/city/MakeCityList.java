package io.github.luigiiorio.jobfinder.city;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipInputStream;

import io.github.luigiiorio.jobfinder.city.CityList.Kind;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Writes the list of the cities from the files of GeoNames, https://download.geonames.org/export/dump (CC BY 4.0). Run by hand, how is in
 * docs/10-cities.md. The first argument is the folder with the files: XX.zip for each of our countries, cities500.zip and
 * alternateNamesV2.zip.
 */
final class MakeCityList {

    private static final Set<String> LIVED_IN = Set.of("PPL", "PPLA", "PPLA2", "PPLA3", "PPLA4", "PPLA5", "PPLC", "PPLG", "PPLL", "PPLF", "PPLS", "PPLX");
    private static final Set<String> AREAS = Set.of("RGN", "RGNE", "RGNL", "RGNH");
    /** They are codes, addresses or sounds, not names. */
    private static final Set<String> NOT_NAMES = Set.of("link", "wkdt", "post", "iata", "icao", "faac", "tcid", "unlc", "abbr", "lauc", "phon", "piny", "fr_1793", "nuts");
    private static final Set<String> KNOWN_ELSEWHERE = Set.of("link", "post", "unlc");
    /** The number on GeoNames -> the name that everybody uses, where GeoNames has the official one or the one of the old town. */
    private static final Map<Integer, String> USUAL_NAMES = Map.of(2759879, "Almere", 2749680, "Noordwijk", 3110044, "San Sebastián", 3175537, "Jesi");
    /** A city of another country with fewer people is not what an ad means. */
    private static final int KNOWN_OUTSIDE = 15_000;

    /** The columns of GeoNames that we use. */
    private static final class Place {
        final int id;
        /** The one to show. */
        String name;
        final String ascii;
        final double latitude;
        final double longitude;
        final String code;
        final String country;
        final String[] areas;
        final int population;
        Kind kind;
        Place parent;
        /** Plain name -> if it is a main one. */
        final Map<String, Boolean> keys = new HashMap<>();
        /** A page on Wikipedia, a post code or a code of the UN: somebody else knows it too. */
        boolean known;
        /** The first is the best one. */
        final List<String> english = new ArrayList<>();

        Place(String[] row) {
            id = Integer.parseInt(row[0]);
            name = row[1];
            ascii = row[2];
            latitude = Double.parseDouble(row[4]);
            longitude = Double.parseDouble(row[5]);
            code = row[7];
            country = row[8];
            areas = Arrays.copyOfRange(row, 10, 14);
            population = (int) Long.parseLong(row[14]);
        }

        /** Its town hall: the most precise area it has. Null without one. */
        String municipality() {
            int last = 3;
            while (last > 0 && areas[last].isEmpty()) {
                last--;
            }
            return last == 0 ? null : area(last);
        }

        String area(int level) {
            return country + "." + String.join(".", Arrays.copyOf(areas, level + 1));
        }

        double kilometresTo(Place other) {
            double x = Math.toRadians(other.longitude - longitude) * Math.cos(Math.toRadians((latitude + other.latitude) / 2));
            return 6371 * Math.hypot(x, Math.toRadians(other.latitude - latitude));
        }

        /** Without an English name it keeps its own: Bari, Metzingen. */
        void chooseTheEnglishName() {
            english.stream().filter(one -> one.chars().allMatch(letter -> letter < 0x250 || letter == 0x2019)).findFirst().ifPresent(best -> name = best);
        }

        /** Its English name is the one that people use: "Patras", where GeoNames prefers "Pátrai". */
        void addTheNamesOfWikidata(Map<String, String> names) {
            String best = PlainName.of(names.get("en"));
            if (english.isEmpty() || english.stream().anyMatch(one -> PlainName.of(one).equals(best))) {
                english.addFirst(names.get("en"));
            }
            for (String one : names.values()) {
                key(PlainName.of(one), false);
                key(PlainName.withTwoLetters(one), false);
            }
        }

        void key(String plain, boolean main) {
            if (!plain.isEmpty()) {
                keys.merge(plain, main, Boolean::logicalOr);
            }
        }
    }

    private final Path folder;
    private final Map<Integer, Place> places = new TreeMap<>();
    private final Map<String, Place> areas = new HashMap<>();

    private MakeCityList(Path folder) {
        this.folder = folder;
    }

    public static void main(String[] arguments) throws IOException {
        MakeCityList list = new MakeCityList(Path.of(arguments[0]));
        list.read();
        list.findTheCitiesOfTheDistricts();
        list.addTheNames();
        list.leaveOutTheHamletsInDoubt();
        list.write(Path.of(arguments[1]));
    }

    private void read() throws IOException {
        Set<Integer> known = new HashSet<>();
        lines("cities500.zip", "cities500.txt", row -> {
            known.add(Integer.parseInt(row[0]));
            if (!AllowedCountries.CODES.contains(row[8]) && Long.parseLong(row[14]) >= KNOWN_OUTSIDE && !row[7].equals("PPLX")) {
                add(new Place(row), Kind.OUTSIDE);
            }
        });
        for (String country : AllowedCountries.CODES) {
            lines(country + ".zip", country + ".txt", row -> {
                if (row[6].equals("P") && LIVED_IN.contains(row[7])) {
                    Place place = new Place(row);
                    add(place, row[7].equals("PPLX") ? Kind.DISTRICT : known.contains(place.id) ? Kind.CITY : Kind.HAMLET);
                } else if (row[7].equals("ADM1") || row[7].equals("ADM2") || AREAS.contains(row[7])) {
                    Place area = new Place(row);
                    add(area, Kind.REGION);
                    if (row[7].startsWith("ADM")) {
                        areas.put(area.area(row[7].equals("ADM1") ? 0 : 1), area);
                    }
                }
            });
        }
    }

    private void add(Place place, Kind kind) {
        place.kind = kind;
        places.put(place.id, place);
    }

    /**
     * A part of a city is one that GeoNames calls so, in the same municipality and not far from its middle: the larger the city, the farther.
     * Without a city like this it is a town of its own.
     */
    private void findTheCitiesOfTheDistricts() {
        Map<String, Place> cities = new HashMap<>();
        for (Place place : places.values()) {
            if (place.kind == Kind.CITY && place.municipality() != null) {
                cities.merge(place.municipality(), place, (one, other) -> one.population >= other.population ? one : other);
            }
        }
        for (Place place : places.values()) {
            Place city = place.municipality() == null ? null : cities.get(place.municipality());
            // "Paris 09 Opéra" is a town for GeoNames
            boolean numbered = city != null && place.kind == Kind.CITY && place.name.matches("\\Q" + city.name + "\\E \\d.*");
            if (place.kind != Kind.DISTRICT && !numbered) {
                continue;
            }
            if (city != null && city != place && place.kilometresTo(city) <= 3 + 0.012 * Math.sqrt(city.population) && place.population <= city.population) {
                place.kind = Kind.DISTRICT;
                place.parent = city;
            } else {
                place.kind = place.population >= 500 ? Kind.CITY : Kind.HAMLET;
            }
        }
    }

    private void addTheNames() throws IOException {
        for (Place place : places.values()) {
            place.key(PlainName.of(place.name), true);
            place.key(PlainName.of(place.ascii), true);
            place.key(PlainName.withTwoLetters(place.name), true);
        }
        lines("alternateNamesV2.zip", "alternateNamesV2.txt", row -> {
            Place place = places.get(Integer.parseInt(row[1]));
            if (place != null && KNOWN_ELSEWHERE.contains(row[2])) {
                place.known = true;
            }
            if (place == null || place.kind == Kind.HAMLET || NOT_NAMES.contains(row[2]) || place.kind == Kind.OUTSIDE && !row[2].equals("en")
                    || isSet(row, 6) || isSet(row, 7) || isCode(row[3])) {
                return;
            }
            if (row[2].equals("en")) {
                // The preferred one, the one that is also the main name, the others
                place.english.add(isSet(row, 4) || row[3].equals(place.name) && !place.english.isEmpty() ? 0 : place.english.size(), row[3]);
            }
            place.key(PlainName.of(row[3]), false);
            place.key(PlainName.withTwoLetters(row[3]), false);
        });
        addTheNamesOfWikidata();
        places.values().stream().filter(place -> place.kind != Kind.DISTRICT).forEach(Place::chooseTheEnglishName);
        USUAL_NAMES.forEach((id, name) -> places.get(id).name = name);
        Cities.all().forEach((country, cities) -> cities.forEach(city -> places.values().stream()
                .filter(place -> place.kind == Kind.CITY && place.country.equals(country) && place.keys.containsKey(PlainName.of(city)))
                .max(Comparator.comparingInt(place -> place.population)).orElseThrow().name = city));
        for (Place place : places.values()) {
            for (Map.Entry<String, Boolean> key : List.copyOf(place.keys.entrySet())) {
                place.key(PlainName.withoutSmallWords(key.getKey()), false);
            }
        }
    }

    /**
     * GeoNames does not have all the names: Milan had no Greek one. Only for the cities of a certain size, because the others have the same name
     * everywhere. Many pages have the number of one city, also the ones of its castle and of a company there: only a page with an English name
     * that GeoNames knows too is the one of the city.
     */
    private void addTheNamesOfWikidata() throws IOException {
        Map<Integer, Map<String, Map<String, String>>> pages = new HashMap<>();
        for (String line : Files.readAllLines(folder.resolve("wikidata.tsv"))) {
            String[] row = line.split("\t");
            if (row.length == 4 && !row[2].equals("mul")) {
                pages.computeIfAbsent(Integer.parseInt(row[0]), id -> new HashMap<>()).computeIfAbsent(row[1], page -> new HashMap<>()).put(row[2], row[3]);
            }
        }
        pages.forEach((id, all) -> {
            Place place = places.get(id);
            if (place != null) {
                all.values().stream().filter(names -> names.containsKey("en") && place.keys.containsKey(PlainName.of(names.get("en"))))
                        .max(Comparator.comparingInt(Map::size)).ifPresent(names -> place.addTheNamesOfWikidata(names));
            }
        });
    }

    private static boolean isSet(String[] row, int column) {
        return row.length > column && row[column].equals("1");
    }

    /** "MO", "ABC": GeoNames has many of them among the names. */
    private static boolean isCode(String name) {
        return name.length() < 3 && name.chars().allMatch(letter -> letter < 0x250) || name.matches("[A-Z]{3,4}|.*\\d.*|North|South|East|West");
    }

    /**
     * Two hamlets with the same name in a country can never be told apart, and one with the name of a city or of a region never wins.
     * GeoNames has 500,000 of them: the ones that nobody else knows would only take memory.
     */
    private void leaveOutTheHamletsInDoubt() {
        Map<String, Integer> times = new HashMap<>();
        for (Place place : places.values()) {
            if (place.kind != Kind.OUTSIDE) {
                place.keys.keySet().forEach(key -> times.merge(place.country + key, 1, Integer::sum));
            }
        }
        places.values().removeIf(place -> place.kind == Kind.HAMLET && (!place.known || place.keys.keySet().stream().anyMatch(key -> times.get(place.country + key) > 1)));
    }

    private void write(Path file) throws IOException {
        List<Place> all = new ArrayList<>(places.values());
        Map<Place, Integer> numbers = new HashMap<>();
        all.forEach(place -> numbers.put(place, numbers.size()));
        List<String> countries = all.stream().map(place -> place.country).distinct().sorted(Comparator.comparing((String code) -> !AllowedCountries.CODES.contains(code)).thenComparing(code -> code)).toList();
        TreeMap<byte[], List<Integer>> keys = new TreeMap<>(Arrays::compareUnsigned);
        for (Place place : all) {
            place.keys.forEach((key, main) -> keys.computeIfAbsent(key.getBytes(StandardCharsets.UTF_8), none -> new ArrayList<>())
                    .add(numbers.get(place) * 2 + (main ? 1 : 0)));
        }
        try (OutputStream out = Files.newOutputStream(file); DataOutputStream data = new DataOutputStream(new GZIPOutputStream(out, 1 << 16) {{
            def.setLevel(9);
        }})) {
            data.writeInt(CityList.SHAPE);
            data.writeUTF(String.join(" ", countries));
            ints(data, all.stream().mapToInt(place -> place.id).toArray());
            bytes(data, all.stream().map(place -> (byte) place.kind.ordinal()).toList());
            bytes(data, all.stream().map(place -> (byte) countries.indexOf(place.country)).toList());
            ints(data, all.stream().mapToInt(place -> numberOf(place, 0, numbers)).toArray());
            ints(data, all.stream().mapToInt(place -> numberOf(place, 1, numbers)).toArray());
            ints(data, all.stream().mapToInt(place -> place.population).toArray());
            ints(data, all.stream().mapToInt(place -> place.parent == null ? -1 : numbers.get(place.parent)).toArray());
            texts(data, all.stream().map(place -> place.name.getBytes(StandardCharsets.UTF_8)).toList());
            texts(data, List.copyOf(keys.keySet()));
            int[] starts = new int[keys.size() + 1];
            int number = 0;
            for (List<Integer> found : keys.values()) {
                starts[number + 1] = starts[number++] + found.size();
            }
            ints(data, starts);
            ints(data, keys.values().stream().flatMap(List::stream).mapToInt(Integer::intValue).toArray());
        }
        Map<Kind, Integer> counted = new TreeMap<>();
        all.forEach(place -> counted.merge(place.kind, 1, Integer::sum));
        System.out.println(counted + ", " + keys.size() + " names, " + Files.size(file) / 1024 + " KB");
    }

    private int numberOf(Place place, int level, Map<Place, Integer> numbers) {
        Place area = place.kind == Kind.OUTSIDE || place.areas[level].isEmpty() ? null : areas.get(place.area(level));
        return area == null ? -1 : numbers.get(area);
    }

    private static void ints(DataOutputStream data, int[] numbers) throws IOException {
        data.writeInt(numbers.length * 4);
        for (int number : numbers) {
            data.writeInt(number);
        }
    }

    private static void bytes(DataOutputStream data, List<Byte> bytes) throws IOException {
        data.writeInt(bytes.size());
        for (byte one : bytes) {
            data.writeByte(one);
        }
    }

    private static void texts(DataOutputStream data, List<byte[]> texts) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        int[] starts = new int[texts.size() + 1];
        for (int i = 0; i < texts.size(); i++) {
            all.write(texts.get(i));
            starts[i + 1] = all.size();
        }
        data.writeInt(all.size());
        all.writeTo(data);
        ints(data, starts);
    }

    private void lines(String zip, String name, Consumer<String[]> reader) throws IOException {
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(folder.resolve(zip)))) {
            while (!in.getNextEntry().getName().equals(name)) {
                // the readme
            }
            BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16);
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                reader.accept(line.split("\t", -1));
            }
        }
    }
}
