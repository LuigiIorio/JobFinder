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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipInputStream;

import io.github.luigiiorio.jobfinder.city.CityList.Kind;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Writes the list of the cities from the files of GeoNames, https://download.geonames.org/export/dump (CC BY 4.0). Run by hand, how is in
 * docs/09-cities.md. The first argument is the folder with the files: XX.zip for each of our countries, cities500.zip and
 * alternateNamesV2.zip.
 */
final class MakeCityList {

    private static final Set<String> LIVED_IN = Set.of("PPL", "PPLA", "PPLA2", "PPLA3", "PPLA4", "PPLA5", "PPLC", "PPLG", "PPLL", "PPLF", "PPLS", "PPLX");
    private static final Set<String> AREAS = Set.of("RGN", "RGNE", "RGNL", "RGNH");
    /** They are codes, addresses or sounds, not names. */
    private static final Set<String> NOT_NAMES = Set.of("link", "wkdt", "post", "iata", "icao", "faac", "tcid", "unlc", "abbr", "lauc", "phon", "piny", "fr_1793", "nuts");
    private static final Set<String> KNOWN_ELSEWHERE = Set.of("link", "post", "unlc");
    /** The number on GeoNames -> the name that everybody uses, where GeoNames has the official one or the one of the old town. */
    private static final Map<Integer, String> USUAL_NAMES = Map.ofEntries(Map.entry(2759879, "Almere"), Map.entry(2921528, "Geldern"), Map.entry(2812145, "Weinstadt"), Map.entry(2509305, "La Zubia"), Map.entry(2509669, "El Verger"), Map.entry(2749812, "Noordwijk"), Map.entry(3110044, "San Sebastián"),
            Map.entry(3175628, "Jesi"), Map.entry(3171728, "Padua"), Map.entry(2523083, "Syracuse"), Map.entry(2519752, "Castellón de la Plana"), Map.entry(3416706, "Hafnarfjörður"),
            Map.entry(3417195, "Garðabær"), Map.entry(3168175, "San Lazzaro di Savena"), Map.entry(2760416, "Zwettl"), Map.entry(726141, "Tutrakan"), Map.entry(730987, "Galabovo"), Map.entry(3143034, "Øvre Årdal"), Map.entry(2766643, "Sankt Johann im Pongau"), Map.entry(2896817, "Ibbenbüren"), Map.entry(146732, "Agios Dometios"), Map.entry(733515, "Balchik"), Map.entry(2622372, "Faxe"), Map.entry(2849156, "Reichenbach im Vogtland"),
            Map.entry(2876147, "Lohr am Main"), Map.entry(3113157, "O Porriño"), Map.entry(3159954, "Brønnøysund"), Map.entry(2659529, "Murten"), Map.entry(2661001, "Domat/Ems"), Map.entry(2562518, "Santa Venera"), Map.entry(3110458, "San Lorenzo de El Escorial"), Map.entry(2762714, "Premstätten"), Map.entry(3107112, "Rivas-Vaciamadrid"), Map.entry(2627309, "Sauðárkrókur"),
            Map.entry(2739723, "Santa Maria da Feira"), Map.entry(3133819, "Trysil"), Map.entry(678817, "Drobeta-Turnu Severin"), Map.entry(2659219, "Pfäffikon"), Map.entry(2659220, "Pfäffikon"),
            Map.entry(146796, "Aradippou"), Map.entry(2965694, "Carrigtwohill"), Map.entry(3189386, "Sveta Nedelja"), Map.entry(3415496, "Keflavík"), Map.entry(3415021, "Mosfellsbær"),
            Map.entry(3073789, "Karviná"), Map.entry(2629833, "Húsavík"), Map.entry(146735, "Agios Athanasios"), Map.entry(146637, "Engomi"), Map.entry(146209, "Paralimni"), Map.entry(864723, "Mārupe"), Map.entry(2562946, "Gżira"), Map.entry(2567539, "San Ġwann"), Map.entry(2844056, "Rothenburg ob der Tauber"));
    /** Names that GeoNames does not have. */
    private static final Map<Integer, String> ALSO_CALLED = Map.ofEntries(Map.entry(2658950, "Risch-Rotkreuz"), Map.entry(2562305, "Il-Belt Valletta"), Map.entry(3133880, "Trondhjem"), Map.entry(6692632, "Attiki/Αττικής"), Map.entry(3174659, "Leghorn"), Map.entry(2960457, "Hesperingen"), Map.entry(2960391, "Käl"), Map.entry(667227, "Sighetul Marmației"), Map.entry(3105575, "Villagarcía de Arosa"), Map.entry(2977824, "Saint-Ouen"), Map.entry(3169522, "Reggio"), Map.entry(2523630, "Reggio"));
    /** The offices of La Défense are in three small towns, and everybody writes "Paris La Défense". Juan-les-Pins is a part of Antibes, Skärholmen of Stockholm, Starý Bohumín of Bohumín, Katwijk aan Zee of Katwijk, Wijgmaal of Leuven.
     * La Puebla del Río, La Mojonera, O Páramo, Lichtenau and Plößberg are there twice, one time in the wrong place. */
    private static final Map<Integer, Integer> PART_OF = Map.ofEntries(Map.entry(2783692, 2792482), Map.entry(8504417, 2988507), Map.entry(3012142, 3037456), Map.entry(2678127, 2673730), Map.entry(3065281, 3079129), Map.entry(2753010, 2753011), Map.entry(2515620, 6361034), Map.entry(2515755, 6355618), Map.entry(3114318, 3114317), Map.entry(2878138, 8629617), Map.entry(2853147, 2853146));
    /** Limbourg is a small town in Belgium, and "Limburg" the province there. Thy is the region of Hurup. El Escorial is the town next to San Lorenzo.
     * Verl and Werl, Għajnsielem and Mġarr, Habo and Bålsta are two towns. */
    private static final Map<Integer, String> NOT_ITS_NAME = Map.of(2792348, "limburg", 2619624, "thy", 3110458, "el escorial", 2953504, "baden", 2627130, "hvanneyri",
            2562734, "ghajnsielem", 2810878, "verl", 2723567, "habo", 453751, "ruse");
    /** Where two towns with one town hall, "Pijnacker-Nootdorp", are still two towns for everybody. */
    private static final Set<String> TWO_TOWNS = Set.of("NL", "DK");
    /** One town hall, but everybody says only Louvain-la-Neuve. */
    private static final int OTTIGNIES_LOUVAIN_LA_NEUVE = 7647765;
    /** The areas that are parts of a city, where GeoNames does not say it. Bratislava and Košice are more than one county, and so is Dublin with its suburbs. */
    private static final Map<String, Integer> AREAS_OF_A_CITY = Map.ofEntries(Map.entry("SK.02.101", 3060972), Map.entry("SK.02.102", 3060972), Map.entry("SK.02.103", 3060972),
            Map.entry("SK.02.104", 3060972), Map.entry("SK.02.105", 3060972), Map.entry("SK.03.802", 724443), Map.entry("SK.03.803", 724443), Map.entry("SK.03.804", 724443),
            Map.entry("SK.03.805", 724443), Map.entry("IE.L.33", 2964574), Map.entry("IE.L.34", 2964574), Map.entry("IE.L.35", 2964574), Map.entry("IE.L.39", 2964574));
    /** Not a part of the larger one near them: Dún Laoghaire, Swords, Malahide, Portmarnock, Kinsealy, Rivermeade, Saggart, the airports of Amsterdam and
     * Copenhagen, El Ejido, Søborg, and Engomi, that has the offices next to Nicosia. */
    private static final Set<Integer> ON_THEIR_OWN = Set.of(2744904, 2964506, 2961297, 2962725, 2962019, 8658946, 8644018, 2961636, 10173839, 2518494, 2619030, 2613205, 146637);
    /** "South Dublin" is a county, and it is there as one too. Schiphol-Rijk is one more name of Schiphol, Komárno is there twice, and
     * the other Engomi is a village. Attiki is all the region of Athens, not a quarter, and Baden a region. There is only one Hinnerup, one Nykvarn and one El Casar, and the Lystrup of the offices is in Aarhus. */
    private static final Set<Integer> NOT_PLACES = Set.of(6697759, 10173838, 3059435, 146638, 264354, 2953505, 2620287, 2617175, 2687690, 2518597);
    /** Here a municipality is one city with its quarters. In the others it can have many towns: Haarlemmermeer, Sintra. */
    private static final Set<String> ONE_CITY_EACH = Set.of("AT", "BE", "CZ", "DE", "ES", "FI", "FR", "HU", "IT", "NO", "PL", "SE", "SK");
    /** Heverlee is Leuven, but Sandvika is not only a part of Bærum: these municipalities are very wide. */
    private static final Set<String> WITH_TOWNS_FAR_AWAY = Set.of("ES", "FI", "NO", "SE");
    /** Călărași has the inhabitants of a village there, and Leidschendam, Colmar-Berg, Sandvika, Ropaži and Hvanneyri have none. */
    private static final Map<Integer, Integer> POPULATION = Map.of(673150, 58_000, 2751769, 36_000, 6693285, 2_400, 3140128, 15_000, 456090, 3_000, 3415779, 250);
    /** "Zell (ZH)": for everybody only Zell. */
    private static final Pattern ITS_CANTON = Pattern.compile(" \\([A-Z]{2}\\)$");
    /** "Wülflingen (Kreis 6)" in Winterthur. */
    private static final Pattern A_PART = Pattern.compile("\\(Kreis \\d+\\)");
    /** The level of the area that has a town hall. In the other countries it is 2 (ADM3). */
    private static final Map<String, Integer> TOWN_HALL = Map.ofEntries(Map.entry("DE", 3), Map.entry("FR", 3), Map.entry("BE", 3), Map.entry("DK", 1),
            Map.entry("SE", 1), Map.entry("NO", 1), Map.entry("NL", 1), Map.entry("PT", 1), Map.entry("EE", 1), Map.entry("LT", 1), Map.entry("LU", 1),
            Map.entry("RO", 1), Map.entry("BG", 1), Map.entry("HR", 1), Map.entry("MT", 1), Map.entry("CY", 1));
    /** Not how people call a city: "Ballerup Municipality", "Gmina Śrem", "Province of Macerata". */
    private static final Pattern ITS_ARTICLE = Pattern.compile("(?i)(.+), ?(el|la|los|las|els|les|o|a|os|as)");
    private static final Pattern AN_OFFICE = Pattern.compile("(?i)\\b(municipality|gmina|province|district|county|commune|comune|city|town|tower|rajonas|kommune?|region|canton|metropolitan|station|castle|parish)\\b");
    /** "am Neckar", after the name of the town. */
    private static final Pattern WHERE_IT_IS = Pattern.compile(" (am|an|im|in|bei|ob|a|i|b|der|auf|unter|vor|di) ");
    private static final int LARGE = 200_000;
    private static final int KNOWN_TO_ALL = 100_000;
    private static final int MUCH_LARGER = 5;
    /** Berlin is the largest city: a village with more people is a mistake of GeoNames. */
    private static final int NOT_POSSIBLE = 4_000_000;
    /** The districts of their capital are not inside its area but next to it, in the same county. */
    private static final Set<String> WITH_AREAS_NEXT_TO_EACH_OTHER = Set.of("RO", "EE");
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
        int population;
        Kind kind;
        Place parent;
        boolean isATownHall;
        final boolean isAPart;
        /** Plain name -> if it is a main one. */
        final Map<String, Boolean> keys = new HashMap<>();
        /** A page on Wikipedia, a post code or a code of the UN: somebody else knows it too. */
        boolean known;
        /** All its names, not yet the main ones. */
        final Set<String> others;
        /** The first is the best one. */
        final List<String> english = new ArrayList<>();

        Place(String[] row) {
            id = Integer.parseInt(row[0]);
            ascii = row[2];
            latitude = Double.parseDouble(row[4]);
            longitude = Double.parseDouble(row[5]);
            code = row[7];
            country = row[8];
            isAPart = A_PART.matcher(row[1]).find();
            name = ITS_CANTON.matcher(A_PART.matcher(clean(row[1])).replaceFirst("").strip()).replaceFirst("");
            areas = Arrays.copyOfRange(row, 10, 14);
            population = POPULATION.getOrDefault(id, (int) Long.parseLong(row[14]));
            others = code.startsWith("PPLA") ? Arrays.stream(row[3].split(",")).map(PlainName::of).collect(Collectors.toSet()) : Set.of();
        }

        /** The Romanian letters have a comma, but GeoNames writes many of them with a cedilla. "Kirchheim b.München", "Volketswil / Volketswil (Dorf)". And "Ejido, El" is El Ejido, "Kipfenberg, Markt" only Kipfenberg. */
        String clean(String written) {
            Matcher article = ITS_ARTICLE.matcher(written);
            if (article.matches()) {
                return clean(article.group(2).substring(0, 1).toUpperCase(Locale.ROOT) + article.group(2).substring(1) + " " + article.group(1));
            }
            if (written.contains(",") && !code.equals("PPLX")) {
                return clean(written.substring(0, written.indexOf(',')));
            }
            // The accents of the Greek names are only for who learns Greek: "Koropí"
            String latin = country.equals("GR") || country.equals("CY") ? Normalizer.normalize(Normalizer.normalize(written, Normalizer.Form.NFD).replace("\u0301", ""), Normalizer.Form.NFC) : written;
            return (country.equals("RO") ? written.replace('ş', 'ș').replace('ţ', 'ț').replace('Ş', 'Ș').replace('Ţ', 'Ț') : latin)
                    .replaceAll("\\bb\\.(?=\\p{Lu})", "bei ").replaceAll("^([^/]+) / \\1 .*$", "$1").replace('’', '\'').replaceAll("\\s+", " ").strip();
        }

        /** Its town hall: the most precise area it has. Null without one. */
        String municipality() {
            int last = 3;
            while (last > 0 && areas[last].isEmpty()) {
                last--;
            }
            return areas[last].isEmpty() ? null : area(last);
        }

        String area(int level) {
            return country + "." + String.join(".", Arrays.copyOf(areas, level + 1));
        }

        /** The larger the city, the farther its last houses. */
        boolean isInside(Place city) {
            return city != this && population <= city.population && kilometresTo(city) <= 3 + 0.012 * Math.sqrt(city.population);
        }

        double kilometresTo(Place other) {
            double x = Math.toRadians(other.longitude - longitude) * Math.cos(Math.toRadians((latitude + other.latitude) / 2));
            return 6371 * Math.hypot(x, Math.toRadians(other.latitude - latitude));
        }

        /** Without an English name it keeps its own: Bari, Metzingen. Gdansk is known without its accent, but nobody writes "Isafjordur" in Iceland. */
        void chooseTheEnglishName() {
            english.stream().filter(one -> !AN_OFFICE.matcher(one).find() && one.chars().allMatch(letter -> letter < 0x250 || letter == 0x2019)
                            && (PlainName.of(one).equals(PlainName.of(name)) || !PlainName.of(one).equals(PlainName.withTwoLetters(name)))).findFirst() // not "Guessing" for Güssing
                   
                    .filter(best -> population >= KNOWN_TO_ALL || !PlainName.of(best).equals(PlainName.of(name)) || !best.chars().allMatch(letter -> letter < 0x80)).ifPresent(best -> name = clean(best));
            key(PlainName.of(name), true);
        }

        /** Its English name is the one that people use: "Patras", where GeoNames prefers "Pátrai". */
        void addTheNamesOfWikidata(Map<String, String> names) {
            String best = PlainName.of(names.get("en"));
            boolean known = english.stream().anyMatch(one -> PlainName.of(one).equals(best));
            boolean itsOwnIsEnglish = english.stream().anyMatch(one -> PlainName.of(one).equals(PlainName.of(name)));
            if (known || !itsOwnIsEnglish && (english.isEmpty() || best.equals(PlainName.of(name)))) {
                english.addFirst(names.get("en"));
            }
            for (String one : names.values()) {
                key(PlainName.of(one), false);
                key(PlainName.withTwoLetters(one), false);
            }
        }

        /** "Brøndbyvester" is in Brøndby, "Ottobrunn bei München" in Ottobrunn. */
        void takeTheShorterName(Place hall) {
            if (name.startsWith(hall.name) && !hall.name.isEmpty()) {
                name = hall.name;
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
    private final List<Place> townHalls = new ArrayList<>();
    private final Set<Place> addedHalls = new HashSet<>();

    private MakeCityList(Path folder) {
        this.folder = folder;
    }

    public static void main(String[] arguments) throws IOException {
        MakeCityList list = new MakeCityList(Path.of(arguments[0]));
        list.read();
        list.addTheTownsOfTheTownHalls();
        list.findTheCitiesOfTheDistricts();
        list.addTheNames();
        list.leaveOutTheHamletsInDoubt();
        list.write(Path.of(arguments[1]));
    }

    private void read() throws IOException {
        Set<Integer> known = new HashSet<>();
        lines("cities500.zip", "cities500.txt", row -> {
            known.add(Integer.parseInt(row[0]));
            if (row[8].equals("AX")) { // Åland is in Finland
                row[8] = "FI";
                Arrays.fill(row, 10, 14, "");
                add(new Place(row), Kind.CITY);
                return;
            }
            if (!AllowedCountries.CODES.contains(row[8]) && Long.parseLong(row[14]) >= KNOWN_OUTSIDE && !row[7].equals("PPLX")) {
                add(new Place(row), Kind.OUTSIDE);
            }
        });
        for (String country : AllowedCountries.CODES) {
            lines(country + ".zip", country + ".txt", row -> {
                if (row[6].equals("P") && LIVED_IN.contains(row[7]) && !NOT_PLACES.contains(Integer.parseInt(row[0]))) {
                    Place place = new Place(row);
                    add(place, row[7].equals("PPLX") ? Kind.DISTRICT : known.contains(place.id) || POPULATION.containsKey(place.id) ? Kind.CITY : Kind.HAMLET);
                } else if (row[7].equals("ADM1") || row[7].equals("ADM2") || AREAS.contains(row[7])) {
                    Place area = new Place(row);
                    add(area, POPULATION.containsKey(area.id) ? Kind.CITY : Kind.REGION);
                    if (row[7].startsWith("ADM")) {
                        areas.put(area.area(row[7].equals("ADM1") ? 0 : 1), area);
                    }
                }
                if (row[7].equals("ADM" + (levelOfTheTownHall(country) + 1))) {
                    Place hall = places.getOrDefault(Integer.parseInt(row[0]), new Place(row));
                    if (hall.population < NOT_POSSIBLE) {
                        townHalls.add(hall);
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
     * GeoNames has some towns only as an area with a town hall: Ottobrunn, Haarlemmermeer. Others are there without their inhabitants, or under
     * a shorter name: "Rottenburg", which is Rottenburg am Neckar.
     */
    private void addTheTownsOfTheTownHalls() {
        Map<String, List<Place>> byTownHall = new HashMap<>();
        places.values().stream().filter(place -> place.kind == Kind.CITY || place.kind == Kind.HAMLET).forEach(place -> {
            if (!place.areas[levelOfTheTownHall(place.country)].isEmpty()) {
                byTownHall.computeIfAbsent(place.area(levelOfTheTownHall(place.country)), area -> new ArrayList<>()).add(place);
            }
        });
        Map<String, Place> cities = citiesByTownHall();
        for (Place hall : townHalls) {
            // Vienna has one for each of its districts
            if (IntStream.range(0, levelOfTheTownHall(hall.country)).mapToObj(level -> cities.get(hall.area(level))).anyMatch(city -> city != null && city.population >= LARGE)) {
                continue;
            }
            List<Place> towns = byTownHall.getOrDefault(hall.area(levelOfTheTownHall(hall.country)), List.of());
            hall.name = hall.name.replaceAll("(?iU)(?<![\\w-])(gemeente|gmina|vald|parish|kommune?|obshtina|comuna|općina|grad|municipality( of)?|municipiul|oraș)(?![\\w-])", "").strip();
            String name = PlainName.of(hall.name);
            Optional<Place> town = towns.stream().filter(place -> name.equals(PlainName.of(place.name)) || name.equals(PlainName.of(place.ascii)) || place.others.contains(name)
                    || name.startsWith(PlainName.of(place.name) + " ") && WHERE_IT_IS.matcher(name.substring(PlainName.of(place.name).length())).lookingAt())
                    .max(Comparator.comparingInt(place -> place.population));
            if (town.isPresent()) {
                Place place = town.get();
                place.isATownHall = true;
                place.population = Math.max(place.population, hall.population);
                place.kind = place.population >= 500 || place.country.equals("CY") ? Kind.CITY : place.kind; // GeoNames does not have its inhabitants
                place.key(name, true);
                place.takeTheShorterName(hall);
                continue;
            }
            // "Torino", where the town is "Turin", and "Haarlemmermeer", where almost everybody lives in Hoofddorp
            Optional<Place> center = towns.stream().filter(place -> hall.population > 0 && place.population > 0.4 * hall.population).max(Comparator.comparingInt(place -> place.population));
            if (center.isPresent() && TWO_TOWNS.contains(hall.country) && Arrays.stream(hall.name.split("-")).filter(half -> towns.stream().anyMatch(place -> place.name.equals(half))).count() > 1) {
                continue; // "Sittard-Geleen"
            }
            if (center.isPresent()) {
                center.get().key(name, true);
                center.get().isATownHall = true;
                center.get().takeTheShorterName(hall);
            } else if (hall.population >= 1_000 && !AN_OFFICE.matcher(hall.name).find()) {
                add(hall, Kind.CITY);
                hall.isATownHall = true;
                addedHalls.add(hall);
            }
        }
    }

    private static int levelOfTheTownHall(String country) {
        return TOWN_HALL.getOrDefault(country, 2);
    }

    /**
     * A part of a city is one that GeoNames calls so, or a place in the municipality of a large city. In some countries it must not be far from
     * its middle: the larger the city, the farther. Without a city like this it is a town of its own.
     */
    private void findTheCitiesOfTheDistricts() {
        Map<String, Place> cities = citiesByTownHall();
        Map<String, Place> capitals = places.values().stream().filter(place -> place.code.equals("PPLC"))
                .collect(Collectors.toMap(place -> place.area(1), place -> place, (one, other) -> one));
        Map<String, List<Place>> large = places.values().stream().filter(place -> place.kind == Kind.CITY && !place.code.equals("PPLX") && place.population >= LARGE)
                .collect(Collectors.groupingBy(place -> place.country));
        for (Place place : places.values()) {
            if (place.kind == Kind.REGION || place.kind == Kind.OUTSIDE || place.code.equals("PPLC")) {
                continue;
            }
            if (ON_THEIR_OWN.contains(place.id)) {
                place.kind = Kind.CITY;
                continue;
            }
            // "Paris 09 Opéra" is a town for GeoNames
            boolean itSaysSo = place.code.equals("PPLX") || place.isAPart;
            Place city = null;
            for (int level = 3; level >= 0 && city == null; level--) {
                Place near = place.areas[level].isEmpty() ? null : cities.get(place.area(level));
                // "Podhale" is a quarter of Kielce where nobody lives, and a large region
                boolean oneCity = near != null && (place.population > 0 || near.population >= LARGE) && near.population >= (WITH_TOWNS_FAR_AWAY.contains(place.country) ? LARGE : KNOWN_TO_ALL)
                        && level == levelOfTheTownHall(place.country) && ONE_CITY_EACH.contains(place.country);
                city = near != null && near != place
                        && (itSaysSo || (near.population >= LARGE || oneCity) && !place.isATownHall || place.name.startsWith(near.name + " ") && place.name.matches(".* \\d.*"))
                        && (oneCity || place.isInside(near)) ? near : null;
            }
            Place whole = places.get(AREAS_OF_A_CITY.getOrDefault(place.area(1), 0));
            if (city == null && whole != null && place.isInside(whole)) {
                city = whole;
            }
            // "Újpalota" is a part of Budapest, but GeoNames has it in the county around it
            if (city == null && itSaysSo && !cities.containsKey(place.area(levelOfTheTownHall(place.country)))) {
                city = large.getOrDefault(place.country, List.of()).stream().filter(place::isInside).min(Comparator.comparingDouble(place::kilometresTo)).orElse(null);
            }
            if (city == null && WITH_AREAS_NEXT_TO_EACH_OTHER.contains(place.country) && !place.areas[1].isEmpty()) {
                Place capital = capitals.get(place.area(1));
                city = capital != null && place.isInside(capital) && !place.isATownHall ? capital : null;
            }
            if (PART_OF.containsKey(place.id)) {
                city = places.get(PART_OF.get(place.id));
            }
            if (city != null) {
                place.kind = Kind.DISTRICT;
                place.parent = city;
            } else if (itSaysSo) {
                place.kind = place.population >= 5_000 ? Kind.CITY : Kind.HAMLET;
            }
        }
        for (Place place : places.values()) {
            while (place.parent != null && place.parent.parent != null) {
                place.parent = place.parent.parent;
            }
        }
    }

    private double peopleAround(Place city) {
        Place area = areas.get(city.areas[1].isEmpty() ? city.area(0) : city.area(1));
        return area == null || area.population == 0 ? Double.MAX_VALUE : area.population;
    }

    /** The largest city of each municipality. */
    private Map<String, Place> citiesByTownHall() {
        Map<String, Place> cities = new HashMap<>();
        for (Place place : places.values()) {
            if (place.kind == Kind.CITY && !place.code.equals("PPLX") && place.municipality() != null) {
                cities.merge(place.municipality(), place, (one, other) -> one.population >= other.population ? one : other);
            }
        }
        // Without the area of its town hall a city would take all its region. Prague and Budapest are their region
        cities.values().removeIf(city -> city.areas[levelOfTheTownHall(city.country)].isEmpty()
                && peopleAround(city) > 1.5 * city.population);
        return cities;
    }

    private void addTheNames() throws IOException {
        // "Monòver/Monóvar" is Monòver, that is there as a town too
        addedHalls.stream().filter(hall -> hall.name.contains("/")).forEach(hall -> Stream.of(hall.name.split("/")).forEach(name -> hall.key(PlainName.of(name), true)));
        ALSO_CALLED.forEach((id, names) -> Stream.of(names.split("/")).forEach(name -> places.get(id).key(PlainName.of(name), true)));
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
            place.key(PlainName.of(row[3].replaceAll("['’]", "")), false); // "St Julians"
        });
        addTheNamesOfWikidata();
        places.values().stream().filter(place -> place.kind != Kind.DISTRICT).forEach(Place::chooseTheEnglishName);
        leaveOutTheTownHallsOfATownNearby();
        USUAL_NAMES.forEach((id, name) -> places.get(id).name = name);
        NOT_ITS_NAME.forEach((id, name) -> places.get(id).keys.remove(name));
        joinTheOnesThatAreThereTwice();
        readTheDoubleNames();
        giveTheGreekNamesToTheTownsOfCyprus();
        Cities.all().forEach((country, cities) -> cities.forEach(city -> places.values().stream()
                .filter(place -> place.kind == Kind.CITY && place.country.equals(country) && place.keys.containsKey(PlainName.of(city)))
                .max(Comparator.comparingInt(place -> place.population)).orElseThrow(() -> new IllegalStateException(city + places.values().stream().filter(place -> place.keys.containsKey(PlainName.of(city))).map(place -> " " + place.id + place.name + place.kind + place.population + (place.parent == null ? "" : place.parent.name)).toList())).name = city));
        for (Place place : places.values()) {
            for (Map.Entry<String, Boolean> key : List.copyOf(place.keys.entrySet())) {
                place.key(PlainName.withoutSmallWords(key.getKey()), false);
            }
        }
        shareTheShortNames();
    }

    /** For GeoNames only one city is called "Bad Soden", but there are two that start like this, almost as large: then both have it, and it is a doubt. */
    private void shareTheShortNames() {
        Map<String, List<Place>> byStart = new HashMap<>();
        places.values().stream().filter(place -> place.kind == Kind.CITY && place.population >= 5_000).forEach(place -> {
            String name = PlainName.of(place.name);
            for (int space = name.indexOf(' '); space > 0; space = name.indexOf(' ', space + 1)) {
                byStart.computeIfAbsent(place.country + name.substring(0, space), start -> new ArrayList<>()).add(place);
            }
        });
        Map<String, Integer> wholeNames = new HashMap<>();
        places.values().stream().filter(place -> place.kind == Kind.CITY).forEach(place -> place.keys.forEach((name, main) -> {
            if (main) {
                wholeNames.merge(place.country + name, place.population, Math::max);
            }
        }));
        byStart.forEach((start, cities) -> {
            String name = start.substring(2);
            int largest = cities.stream().mapToInt(city -> city.population).max().orElseThrow();
            // San Sebastián has all its name, but Colmenar is a village, and Colmenar Viejo a city
            boolean isShort = wholeNames.containsKey(start) ? largest > (long) MUCH_LARGER * wholeNames.get(start) : cities.stream().anyMatch(city -> city.keys.containsKey(name));
            if (isShort) {
                cities.stream().filter(city -> (long) MUCH_LARGER * city.population > largest).forEach(city -> city.key(name, false));
            }
        });
    }

    /** With all the names it is clear that the area "Laholms" is the town Laholm, also where the town does not say its area. */
    private void leaveOutTheTownHallsOfATownNearby() {
        Map<String, List<Place>> byName = new HashMap<>();
        places.values().stream().filter(place -> place.kind != Kind.REGION && place.kind != Kind.OUTSIDE && !place.code.equals("PPLX"))
                .forEach(place -> place.keys.keySet().forEach(key -> byName.computeIfAbsent(place.country + key, none -> new ArrayList<>()).add(place)));
        Map<Place, List<Place>> quarters = places.values().stream().filter(place -> place.parent != null).collect(Collectors.groupingBy(place -> place.parent));
        for (Place hall : addedHalls) {
            hall.keys.keySet().stream().flatMap(key -> byName.get(hall.country + key).stream())
                    .filter(place -> !addedHalls.contains(place) && place.kilometresTo(hall) < 15).max(Comparator.comparingInt(place -> place.population))
                    .ifPresent(town -> {
                        town.population = Math.max(town.population, hall.population);
                        town.kind = Kind.CITY;
                        town.parent = null;
                        quarters.getOrDefault(hall, List.of()).forEach(place -> place.parent = town);
                        if (areas.containsValue(hall)) {
                            hall.kind = Kind.REGION;
                        } else {
                            places.remove(hall.id);
                        }
                    });
        }
    }

    /** Borgarnes and Pargas. "Katwijk aan Zee" is a part of Katwijk, and has the same town hall. */
    private void joinTheOnesThatAreThereTwice() {
        Map<String, List<Place>> all = citiesByName();
        for (Place place : List.copyOf(places.values())) {
            for (int space = place.name.indexOf(' '); place.kind == Kind.CITY && !place.isATownHall && place.municipality() != null && space > 0; space = place.name.indexOf(' ', space + 1)) {
                all.getOrDefault(place.country + PlainName.of(place.name.substring(0, space)), List.of()).stream()
                        .filter(town -> town.kind == Kind.CITY && town.isATownHall && town.population >= place.population && town.municipality() != null
                                && town.municipality().equals(place.municipality()) && town.kilometresTo(place) < 5)
                        .findFirst().ifPresent(town -> becomesAPartOf(town, place));
            }
        }
        citiesByName().values().forEach(same -> {
            same.sort(Comparator.comparing((Place place) -> place.population).thenComparing(place -> place.isATownHall).reversed());
            for (int i = 1; i < same.size(); i++) {
                Place place = same.get(i);
                same.subList(0, i).stream().filter(larger -> larger.kind == Kind.CITY && (larger.kilometresTo(place) < 4
                        || larger.municipality() != null && larger.municipality().equals(place.municipality()) && larger.kilometresTo(place) < 10)).findFirst().ifPresent(larger -> becomesAPartOf(larger, place));
            }
        });
    }

    /**
     * "Blankenfelde-Mahlow" is one town, and its two parts are not towns of their own. But "Cergy-Pontoise" is Cergy and Pontoise: without a
     * place with this name we find both.
     */
    private void readTheDoubleNames() {
        Map<String, List<Place>> cities = citiesByName();
        for (Place place : List.copyOf(places.values())) {
            boolean anArea = place.kind == Kind.REGION && place.code.equals("ADM2") && TWO_TOWNS.contains(place.country);
            if (place.kind != Kind.CITY && !anArea) {
                continue;
            }
            Matcher between = Pattern.compile("-| en | e | con | ").matcher(place.name);
            while (between.find()) {
                List<Place> both = Stream.of(place.name.substring(0, between.start()), place.name.substring(between.end()))
                        .map(name -> cities.getOrDefault(place.country + PlainName.of(name), List.of()).stream().filter(town -> town != place && town.kilometresTo(place) < 25)
                                .min(Comparator.comparingDouble(place::kilometresTo)).orElse(null)).toList();
                if (both.contains(null)) {
                    continue;
                }
                boolean hyphen = between.group().equals("-");
                if (hyphen && (TWO_TOWNS.contains(place.country) || place.id == OTTIGNIES_LOUVAIN_LA_NEUVE || !place.isATownHall && !place.code.startsWith("PPLA") && place.population > 1.2 * (both.get(0).population + both.get(1).population))) {
                    both.forEach(town -> town.keys.remove(PlainName.of(place.name)));
                    places.values().stream().filter(quarter -> quarter.parent == place)
                            .forEach(quarter -> quarter.parent = both.stream().min(Comparator.comparingDouble(quarter::kilometresTo)).orElseThrow());
                    if (areas.containsValue(place)) {
                        place.kind = Kind.REGION;
                        place.keys.clear();
                    } else {
                        places.remove(place.id);
                    }
                } else if (!anArea && both.stream().allMatch(town -> town.population <= place.population && town.kilometresTo(place) < 8 && place.municipality().equals(town.municipality()))) {
                    both.forEach(town -> becomesAPartOf(place, town));
                }
                break;
            }
        }
    }

    /** Only the area has it, and the right district: "Κολόσσι". */
    private void giveTheGreekNamesToTheTownsOfCyprus() {
        Map<String, List<Place>> cities = citiesByName();
        List<Place> all = places.values().stream().filter(place -> place.kind == Kind.REGION && place.country.equals("CY") && place.code.equals("ADM2")).toList();
        for (Place area : all) {
            cities.values().stream().flatMap(List::stream).filter(town -> town.country.equals("CY") && town.keys.containsKey(PlainName.of(area.name)) && town.kilometresTo(area) < 4).findFirst().ifPresent(town -> {
                area.keys.keySet().forEach(name -> town.key(name, true));
                if (town.population < 20_000) { // Larnaca is also the name of its district
                    area.keys.clear();
                }
                town.areas[0] = area.areas[0]; // Kolossi is not in Larnaca
            });
        }
    }

    private void becomesAPartOf(Place city, Place part) {
        part.kind = Kind.DISTRICT;
        places.values().stream().filter(place -> place.parent == part).forEach(place -> place.parent = city);
        part.parent = city;
    }

    private Map<String, List<Place>> citiesByName() {
        return places.values().stream().filter(place -> place.kind == Kind.CITY).collect(Collectors.groupingBy(place -> place.country + PlainName.of(place.name)));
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
