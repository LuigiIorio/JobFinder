package io.github.luigiiorio.jobfinder.city;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Every place of our countries with its names in all the languages, from GeoNames (docs/10-cities.md). MakeCityList writes the file.
 * As objects it would take ten times the memory: here everything is in a few arrays, and a name is found by halving.
 */
final class CityList {

    static final String FILE = "/city/cities.bin.gz";
    /** Changes with the shape of the file. */
    static final int SHAPE = 1;

    /** What a place is. In the file it is its number, so the order must stay. */
    enum Kind {
        CITY,
        /** A part of a city: Kreuzberg counts as Berlin. */
        DISTRICT,
        /** A place that GeoNames knows without its inhabitants. It counts only if nothing else has its name. */
        HAMLET,
        /** A state, a province or an area: Puglia is not a city. */
        REGION,
        /** A city of another country: only to notice that a name can mean two cities. */
        OUTSIDE
    }

    /** A place that has the name asked for. main: it is its own name, not the one in another language or a short one. */
    record Match(int place, boolean main) {
    }

    private static final class Loaded {
        private static final CityList ALL = read();
    }

    private final String[] countries;
    private final int[] ids;
    private final byte[] kinds;
    private final byte[] countryOf;
    /** The place of its state and of its province, -1 if they are not known. */
    private final int[] states;
    private final int[] provinces;
    private final int[] populations;
    /** Of a district, its city. */
    private final int[] parents;
    private final byte[] names;
    private final int[] nameStarts;
    private final byte[] keys;
    private final int[] keyStarts;
    /** For each key, where its places start. A place is written as its number times two, plus one if the name is a main one. */
    private final int[] matchStarts;
    private final int[] matches;

    private CityList(DataInputStream in) throws IOException {
        if (in.readInt() != SHAPE) {
            throw new IOException("Another shape of the city list");
        }
        countries = in.readUTF().split(" ");
        ids = ints(in);
        kinds = bytes(in);
        countryOf = bytes(in);
        states = ints(in);
        provinces = ints(in);
        populations = ints(in);
        parents = ints(in);
        names = bytes(in);
        nameStarts = ints(in);
        keys = bytes(in);
        keyStarts = ints(in);
        matchStarts = ints(in);
        matches = ints(in);
    }

    /** Read from the file the first time that it is needed. */
    static CityList all() {
        return Loaded.ALL;
    }

    private static CityList read() {
        try (InputStream file = Objects.requireNonNull(CityList.class.getResourceAsStream(FILE), FILE);
             DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file, 1 << 16), 1 << 16))) {
            return new CityList(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] bytes(DataInputStream in) throws IOException {
        byte[] bytes = new byte[in.readInt()];
        in.readFully(bytes);
        return bytes;
    }

    private static int[] ints(DataInputStream in) throws IOException {
        byte[] bytes = bytes(in);
        int[] numbers = new int[bytes.length / 4];
        ByteBuffer.wrap(bytes).asIntBuffer().get(numbers);
        return numbers;
    }

    /** The places with this plain name, in no order. */
    List<Match> named(String plain) {
        int key = keyOf(plain.getBytes(StandardCharsets.UTF_8));
        if (key < 0) {
            return List.of();
        }
        List<Match> found = new ArrayList<>();
        for (int i = matchStarts[key]; i < matchStarts[key + 1]; i++) {
            found.add(new Match(matches[i] >>> 1, (matches[i] & 1) == 1));
        }
        return found;
    }

    /** Its number. If it is not there, a negative one that says where it would be, like Arrays.binarySearch. */
    private int keyOf(byte[] name) {
        int low = 0;
        int high = keyStarts.length - 2;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            int order = Arrays.compareUnsigned(keys, keyStarts[middle], keyStarts[middle + 1], name, 0, name.length);
            if (order == 0) {
                return middle;
            }
            if (order < 0) {
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return -low - 1;
    }

    /** Every name that starts with this plain text. */
    Stream<String> namesFrom(String plain) {
        byte[] start = plain.getBytes(StandardCharsets.UTF_8);
        int first = keyOf(start);
        return IntStream.range(first < 0 ? -first - 1 : first, keyStarts.length - 1)
                .takeWhile(key -> startsWith(key, start))
                .mapToObj(key -> new String(keys, keyStarts[key], keyStarts[key + 1] - keyStarts[key], StandardCharsets.UTF_8));
    }

    private boolean startsWith(int key, byte[] start) {
        int end = keyStarts[key] + start.length;
        return end <= keyStarts[key + 1] && Arrays.equals(keys, keyStarts[key], end, start, 0, start.length);
    }

    /** -1 if there is no place with this number. */
    int placeOf(int id) {
        int place = Arrays.binarySearch(ids, id);
        return place < 0 ? -1 : place;
    }

    int idOf(int place) {
        return ids[place];
    }

    int size() {
        return ids.length;
    }

    Kind kind(int place) {
        return KINDS[kinds[place]];
    }

    private static final Kind[] KINDS = Kind.values();

    String country(int place) {
        return countries[countryOf[place] & 0xFF];
    }

    int state(int place) {
        return states[place];
    }

    int province(int place) {
        return provinces[place];
    }

    int population(int place) {
        return populations[place];
    }

    /** The city that this place is a part of, or itself. */
    int cityOf(int place) {
        return parents[place] < 0 ? place : parents[place];
    }

    String name(int place) {
        return new String(names, nameStarts[place], nameStarts[place + 1] - nameStarts[place], StandardCharsets.UTF_8);
    }

    City city(int place) {
        return new City(ids[place], name(place), country(place), states[place] < 0 ? null : name(states[place]), populations[place]);
    }
}
