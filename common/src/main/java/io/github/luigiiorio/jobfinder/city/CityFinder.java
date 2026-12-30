package io.github.luigiiorio.jobfinder.city;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.city.CityList.Kind;
import io.github.luigiiorio.jobfinder.city.CityList.Match;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Which city a name is, in any language: "Milano", "Mailand" and "Μιλάνο" are the same one. A name can be the one of many places, and
 * then the country and the region decide. If there is still a doubt there is no answer: a wrong city is worse than none.
 */
public final class CityFinder {

    /** Berlin has 3.4 million people, and the village with the same name 520: nobody means the village. Walldorf in Baden has 15,000, and the other one 2,000. */
    private static final int MUCH_LARGER = 5;
    /** For the cities that everybody knows. */
    private static final int LARGER = 3;
    /** Under this many people two places are both small, and none of the two is the obvious one. */
    private static final int KNOWN_TO_MANY = 1_000;
    private static final int A_REAL_TOWN = 5_000;
    private static final int A_REAL_CITY = 20_000;
    /** A mistake in a short name makes another name. */
    private static final int LONG_ENOUGH_FOR_A_MISTAKE = 6;

    /** A mistake in the name of a small town makes the name of another one, or of a town that we do not know. */
    private static final int KNOWN_TO_ALL = 100_000;
    private static final int A_CITY_BY_ITSELF = 50_000;
    private static final int A_LARGE_TOWN = 10_000;
    /** After a city people write the state, or nothing. */
    private static final Set<String> WITHOUT_DISTRICTS = Set.of("AT", "CZ", "DE", "FI", "PL", "SK");
    private static final Set<String> WITHOUT_PROVINCES = Set.of("DE", "FI");

    /** "Munich area", "Greater Munich", "Province of Milan": wider than the city. */
    private static final Pattern WIDER = Pattern.compile("(?:^| )(?:greater|metropolitan|metro|area|region|province|county|raum|umland|grossraum|landkreis|kreis"
            + "|umgebung|and surroundings|provincia|regione|hinterland|provincie|regio|agglomeration|wojewodztwo|departement|oblast)(?: |$)");
    /** "Paris 9e", "9th arrondissement of Paris", "Lyon 03", "20121 Milano": the city without the number. */
    private static final Pattern NUMBERS = Pattern.compile("(?:^| )(?:(?:d|a|nl|ch|f|fl|i|b|l|sk|cz|pl|se|dk|lv|lt|ee|[a-z]{3}) (?=\\d))?[a-z]{0,2}\\d[\\d ]*(?:e|er|eme|th|st|nd|rd|arrondissement|[a-z]{2}(?= [a-z]{3}))?(?= |$)|\\barrondissement(?: (?:of|de))?\\b|\\bcedex\\b");
    private static final Pattern POST_CODE = Pattern.compile("^(?:[a-z]{1,2} )?\\d[\\d ]*\\d (?=\\p{L})");
    /** "Berlin office", "Metzingen HQ". */
    private static final Pattern THE_OFFICE = Pattern.compile("(?:^| )(?:in office|industrial (?:area|estate|zone|park)|(?:business|science|technology|tech) (?:park|center|centre)|(?:gewerbe|industrie)(?:gebiet|park)|zona industriale|poligono industrial|on site|home ?office|office|offices|headquart?ers?|hq|hub|site|campus|city|stadt|centre|center|remote(?: from)?|hybrid|onsite|homeoffice|teletrabajo|teletravail|remoto|zdalnie|fernarbeit|deutschlandweit|bundesweit|nord|sud"
            + "|noord|zuid|kommune?|gemeente|gemeinde|gmina|comune|municipality|ville|stad|town|linn|vald|novads|pagasts|гр|град)(?= |$)");
    /** What is left before the name: "Hybrid in Berlin", "Comune di Milano". */
    private static final Pattern BEFORE_IT = Pattern.compile("^(?:based in|in|of|di|de) ");
    /** "Ismaning bei München" is Ismaning. */
    private static final Pattern NEAR_ANOTHER = Pattern.compile("^(.+?) (?:bei|b|nahe|near|close|am|pri|pod|bij|kod|langa|k|u|kolo|nord|sud|innopole|kraj|ved|an der|sor for|im|aan) .+$");
    /** Words that a small village has as its name too. */
    private static final Set<String> NOWHERE = Set.of("any", "all", "downtown", "central", "room", "city center", "city centre", "eu", "nord", "sud", "ost", "ouest", "west", "est", "north", "south", "east",
            "centro", "centrum", "zentrum", "port", "bodensee", "moldova",
            "balaton", "pfalz", "crisana", "salento", "karjala", "berry", "anjou", "bourgogne", "valles", "baix llobregat", "douro", "gooi", "lolland",
            "bornholm", "gotland", "zemplin", "gemer", "родопи",
            "tenerife", "gran canaria", "mallorca", "majorca", "menorca", "lanzarote", "fuerteventura");
    private static final Set<String> CAPITALS_LIKE_THEIR_COUNTRY = Set.of("luxembourg", "luxemburg", "letzebuerg", "lussemburgo", "luxemburgo");
    /** The longest true ones are lists of offices. */
    private static final int LONGEST = 300;
    /** Streets have the names of places, and places the names of streets. */
    private static final Pattern A_STREET = Pattern.compile("(?:strasse|str|allee|platz|gasse|weg|ring|damm|ufer|straat|laan|plein|gade|vej|gatan|katu|tie)(?= |$)|^(?:via|viale|piazza|corso|rue|avenue|boulevard|place"
            + "|calle|carrer|avenida|plaza|rua|praca|ulica|ul|aleja|al|street|road|bulevardul|strada) "
            + "|(?<= )(?:ut|utca|u|ter|korut|krt|mnt|maantee|tn|tanav|pst|puiestee|g|gatve|pr|prospektas|iela|gatvi|ulice|nabrezi|namesti|namestie|trida|cesta|οδος)(?= \\d|$)");
    /** "Kauno 16a": the number of a house, after the name of a street. */
    private static final Pattern A_HOUSE = Pattern.compile("\\p{L}{3} \\d{1,3}(?: ?[a-f])?$");
    /** Signs that people write in place of the usual ones: "Berlin – Munich", "Paris • Lyon". */
    private static final Pattern A_DASH = Pattern.compile("[‐‑‒–—―−]");
    private static final Pattern A_SIGN = Pattern.compile("\\s[•·>»→∙|]+\\s");
    private static final Pattern OF_THE = Pattern.compile("(?: (?:de|do|da|dos|das|del|della|di|la|el))+ ");
    private static final List<String> ON_THE_RIVER = List.of("", "an der ", "am ", "a d ", "ob der ", "im ", "nad ", "sur ");
    /** Not the one of "Nové Mesto n/V" and "Tarnowo Podgórne k/Poznania". */
    public static final String A_SLASH = "(?<!(?<!\\p{L})\\p{L})/";
    private static final Pattern MORE_PLACES = Pattern.compile("[,;|()/&+]| - ");
    private static final Pattern ANOTHER_PLACE = Pattern.compile("[;|\\n]|" + A_SLASH);
    private static final Pattern BETWEEN_PLACES = Pattern.compile("[,;|()]| - |" + A_SLASH);

    /** The names of our countries in all their languages. */
    private static final Set<String> COUNTRIES = countries();

    public enum Answer {
        /** One city, without a doubt. */
        FOUND,
        /** A country, a region or an area. */
        NOT_A_CITY,
        /** A city of another country. */
        OUTSIDE,
        /** More than one city has this name. */
        IN_DOUBT,
        /** No place of the list has this name. */
        UNKNOWN
    }

    /** @param city null if the answer is not FOUND */
    public record Found(Answer answer, City city) {

        private static final Found NOT_A_CITY = new Found(Answer.NOT_A_CITY, null);
        private static final Found OUTSIDE = new Found(Answer.OUTSIDE, null);
        private static final Found IN_DOUBT = new Found(Answer.IN_DOUBT, null);
        private static final Found UNKNOWN = new Found(Answer.UNKNOWN, null);
    }

    /** One of the names in a text. */
    public record Part(String name, Found found) {
    }

    private CityFinder() {
    }

    private static Set<String> countries() {
        List<Locale> languages = Stream.of("bg cs da de el en es et fi fr ga hr hu is it lb lt lv mt nl no pl pt ro sk sl sv".split(" ")).map(Locale::of).toList();
        return Stream.concat(Stream.of("grand duchy of luxembourg"), AllowedCountries.CODES.stream().flatMap(code -> languages.stream().map(language -> PlainName.of(Locale.of("", code).getDisplayCountry(language)))))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** The city with this number, empty if it is not one of the list. */
    public static Optional<City> byId(int id) {
        CityList list = CityList.all();
        int place = list.placeOf(id);
        boolean aCity = place >= 0 && (list.kind(place) == Kind.CITY || list.kind(place) == Kind.HAMLET);
        return aCity ? Optional.of(list.city(place)) : Optional.empty();
    }

    /** Also Luxembourg, that is a city too. */
    public static boolean isACountry(String name) {
        return COUNTRIES.contains(PlainName.of(name));
    }

    /** The country of a city that is in the list. */
    public static String countryOf(int id) {
        CityList list = CityList.all();
        return list.country(list.placeOf(id));
    }

    /** "Milano" is Milan, but Kreuzberg is only a part of Berlin. */
    public static boolean isItsName(City city, String name) {
        CityList list = CityList.all();
        return list.named(PlainName.of(name)).stream().anyMatch(match -> match.place() == list.placeOf(city.id()));
    }

    /**
     * @param name      as the ad says it. It can have more than the name: "20121 Milano", "Kreuzberg, Berlin", "Monza (MB)"
     * @param countries where the job can be, as ISO codes. Empty, or with ANYWHERE: all of ours
     * @param place     the whole place in the words of the ad, for its region: "Frankfurt, Brandenburg". Null if there is none
     */
    public static Found find(String name, Collection<String> countries, String place) {
        String start = start(name);
        return new Search(start, countries, place).find(start);
    }

    /** The same, but with each of the cities, if there are more: "Berlin, Munich". */
    public static List<Part> parts(String name, Collection<String> countries, String place) {
        String start = start(name);
        return new Search(start, countries, place).parts(start);
    }

    private static String start(String name) {
        return withTheUsualSigns(name.length() > LONGEST ? name.substring(0, LONGEST) : name);
    }

    /** "Berlin – Munich" as "Berlin - Munich", and "Paris • Lyon" as "Paris ; Lyon". */
    public static String withTheUsualSigns(String name) {
        return A_SIGN.matcher(A_DASH.matcher(name).replaceAll("-")).replaceAll(" ; ");
    }

    /** If the list has a place with exactly this name: "Bolzano/Bozen", but not "Berlin/Munich". */
    public static boolean isOneName(String name, Collection<String> countries) {
        Search search = new Search(name, countries, null);
        return name.length() <= LONGEST && !search.areLargeCities(BETWEEN_PLACES.split(name)) && search.one(PlainName.of(name)).answer != Answer.UNKNOWN;
    }

    /** If the word from start to end is in the middle of a name: the "en" of "2651 AB Berkel en Rodenrijs", but not the one of "Delft en Leiden". */
    public static boolean isInsideAName(String text, int start, int end, Collection<String> countries) {
        String[] before = text.substring(0, start).strip().split("\\s+");
        String[] after = text.substring(end).strip().split("\\s+");
        String word = " " + text.substring(start, end).strip() + " ";
        return IntStream.rangeClosed(1, Math.min(4, before.length)).anyMatch(first -> IntStream.rangeClosed(1, Math.min(3, after.length)).anyMatch(last ->
                isOneName(String.join(" ", Arrays.copyOfRange(before, before.length - first, before.length)) + word + String.join(" ", Arrays.copyOf(after, last)), countries)));
    }

    /**
     * A large city with exactly this name, in whatever country of ours, for when nothing says the country. Empty for "Cartagena": the one in
     * Colombia is larger.
     */
    public static Optional<City> largeCity(String name) {
        CityList list = CityList.all();
        List<Match> all = list.named(PlainName.of(name));
        List<Match> cities = all.stream().filter(match -> match.main() && list.kind(match.place()) == Kind.CITY && list.population(match.place()) >= KNOWN_TO_ALL).toList();
        boolean outside = !cities.isEmpty() && all.stream().anyMatch(match -> list.kind(match.place()) == Kind.OUTSIDE
                && (long) MUCH_LARGER * list.population(match.place()) > list.population(cities.getFirst().place()));
        return cities.size() == 1 && !outside ? Optional.of(list.city(cities.getFirst().place())) : Optional.empty();
    }

    /**
     * If this is how we write a city, in our countries or outside: "Gdynia", "Gdynia, Poland". Not "Milano", that is Milan, and not "Roma":
     * there is a small Swedish town with this name, but nobody means it.
     */
    public static boolean isAnEnglishName(String text) {
        String name = PlainName.of(text.split(",", 2)[0]);
        String all = " " + PlainName.of(text);
        // "Valence" alone is mostly the one in Spain, but not in "Valence, France"
        String ours = AllowedCountries.CODES.stream().filter(code -> all.endsWith(" " + PlainName.of(AllowedCountries.nameOf(code)))).findFirst().orElse(null);
        return isWritten(name, ours) || COUNTRIES.stream().anyMatch(country -> name.endsWith(" " + country)
                && isWritten(name.substring(0, name.length() - country.length() - 1), ours));
    }

    /** "Neustadt" and "Reggio" are right too: they are the start of the name of more than one city. */
    private static boolean isWritten(String name, String country) {
        CityList list = CityList.all();
        List<Integer> places = list.named(name).stream().map(Match::place).filter(place -> country == null || list.country(place).equals(country)).toList();
        boolean aRegion = places.stream().anyMatch(place -> list.kind(place) == Kind.REGION); // Bavaria is also a hamlet somewhere
        long largest = places.stream().filter(place -> list.kind(place) == Kind.CITY).mapToInt(list::population).max().orElse(0);
        return places.stream().filter(place -> list.kind(place) == Kind.CITY || list.kind(place) == Kind.OUTSIDE || list.kind(place) == Kind.HAMLET && !aRegion)
                .filter(place -> (long) MUCH_LARGER * list.population(place) >= largest)
                .anyMatch(place -> (PlainName.of(list.name(place)) + " ").startsWith(name + " "));
    }

    /** If the country has another city with the same name: then the name alone does not say which one it is. */
    public static boolean hasANamesake(City city) {
        CityList list = CityList.all();
        return list.named(PlainName.of(city.name())).stream().map(Match::place)
                .anyMatch(place -> list.kind(place) == Kind.CITY && list.idOf(place) != city.id() && list.country(place).equals(city.country())
                        && list.population(place) >= Math.min(KNOWN_TO_MANY, city.population()) && PlainName.of(list.name(place)).equals(PlainName.of(city.name())));
    }

    /** One search: it knows where the job can be. */
    private static final class Search {

        private final CityList list = CityList.all();
        private final Collection<String> countries;
        private final boolean anywhere;
        private final String place;
        private final List<Region> regions;
        /** The states of the post code in the ad. Empty without one. */
        private final Set<String> statesOfThePostCode;

        /**
         * @param alsoACity Madrid is both. Then it says where another city is only right after it: "Alcobendas, Madrid", but not "Madrid; Bilbao"
         * @param before    the names before it in the same place
         */
        private record Region(String name, List<Integer> places, boolean alsoACity, Set<String> before) {
        }

        Search(String name, Collection<String> countries, String place) {
            this.countries = countries;
            this.place = place;
            this.anywhere = countries.isEmpty() || countries.contains(AllowedCountries.ANYWHERE);
            String text = place == null ? name : name + ";" + place;
            this.regions = Arrays.stream(ANOTHER_PLACE.split(countries.contains("CH") ? PlainName.withTheCantons(text) : text)).flatMap(this::regionsIn).toList();
            this.statesOfThePostCode = GermanPostCodes.statesIn(text);
        }

        private Stream<Region> regionsIn(String place) {
            List<String> parts = Arrays.stream(BETWEEN_PLACES.split(place)).map(PlainName::of).filter(part -> !part.isEmpty()).toList();
            return IntStream.range(0, parts.size()).mapToObj(i -> region(parts.get(i), Set.copyOf(parts.subList(0, i)))).filter(region -> !region.places.isEmpty());
        }

        private Region region(String written, Set<String> before) {
            String name = PlainName.regionInFull(written);
            List<Match> matches = here(list.named(name));
            List<Integer> places = matches.stream().map(Match::place).filter(place -> list.kind(place) == Kind.REGION).toList();
            boolean alsoACity = matches.stream().filter(match -> list.kind(match.place()) == Kind.CITY && weight(match) >= KNOWN_TO_MANY)
                    .anyMatch(city -> places.stream().noneMatch(region -> isTheStateOfAnotherCity(region, city.place())));
            return new Region(name, places, alsoACity, before);
        }

        /** "Brandenburg, Germany" does not say that Brandenburg is in Brandenburg: the name itself is not a region here. */
        private boolean isInTheRegion(int place, String name, boolean alsoACity) {
            return regions.stream().filter(region -> !region.name.equals(name) && region.alsoACity == alsoACity && (!alsoACity || region.before.contains(name)))
                    .anyMatch(region -> region.places.stream().anyMatch(area -> isIn(place, area)));
        }

        /** What each part of the name is. A part that only says where the city is, or that has no place in it, is not there. */
        List<Part> parts(String all) {
            String name = withoutTheCountry(all);
            String plain = PlainName.of(name);
            Found whole = one(plain);
            // "Bolzano/Bozen" is also the name of a province, and "Praha 4" the one of an area
            String[] written = Arrays.stream(BETWEEN_PLACES.split(name)).flatMap(this::twoCities).toArray(String[]::new);
            if (whole.answer != Answer.UNKNOWN && !areLargeCities(written) && (whole.answer != Answer.NOT_A_CITY || written.length < 2 && !NUMBERS.matcher(plain).find() && !THE_OFFICE.matcher(plain).find())) {
                return List.of(new Part(name, inTheWordsOfThePlace(plain, whole)));
            }
            List<String> texts = inOne(Arrays.stream(written).map(PlainName::of).filter(part -> !part.isEmpty()).toList()).stream()
                    .filter(part -> !isAStreet(part)).map(this::withoutTheRest).toList();
            Set<String> streets = Arrays.stream(written).map(PlainName::of).filter(part -> A_HOUSE.matcher(part).find()).map(this::withoutTheRest).collect(Collectors.toSet());
            // "Portland, OR": there is a Swedish village called Or. But "Ås, Akershus" is a town
            List<String> names = IntStream.range(0, texts.size()).filter(i -> texts.get(i).length() > (i == 0 ? 0 : 2)).mapToObj(texts::get).toList();
            Set<String> addresses = Arrays.stream(written).map(PlainName::of).filter(part -> part.matches(".*\\d.*")).map(this::withoutTheRest).collect(Collectors.toSet());
            List<Found> alone = names.stream().map(this::onePart).toList();
            boolean oneWithoutANumber = IntStream.range(0, names.size()).anyMatch(i -> alone.get(i).city != null && !streets.contains(names.get(i)));
            // "Vilnius, Kauno 16" is a street, but "Graz, Wien 10" is a city
            List<Found> found = IntStream.range(0, names.size()).mapToObj(i -> alone.get(i).answer == Answer.IN_DOUBT && isATownInTheStateOf(names.get(i), alone) ? alone.get(i) : oneWithoutANumber && streets.contains(names.get(i)) && alone.get(i).city != null
                    && !(WITH_NUMBERS.contains(alone.get(i).city.name()) && isItsName(alone.get(i).city, names.get(i))) ? Found.IN_DOUBT : theCityOfTheQuarter(names.get(i), alone.get(i).city, alone).orElse(alone.get(i))).toList();
            // "Fürth (Odenwald)" is not the large one, but we do not know the Odenwald
            boolean anotherOne = name.contains("(") && IntStream.range(0, names.size()).anyMatch(i -> found.get(i).answer == Answer.UNKNOWN && names.get(i).length() > 2)
                    && found.stream().anyMatch(one -> one.city != null && hasANamesake(one.city));
            if (anotherOne) {
                return List.of(new Part(name, Found.IN_DOUBT));
            }
            int first = IntStream.range(0, names.size()).filter(i -> found.get(i).city != null).findFirst().orElse(names.size());
            List<Integer> places = IntStream.range(0, names.size()).filter(i -> switch (found.get(i).answer) {
                case FOUND -> !isOneOfTheCountries(names.get(i), names) && !isTheAreaOfAnother(names.get(i), found.get(i).city, found.subList(0, i))
                        && !isTheAreaOfADoubt(names.get(i), found.get(i).city, names.subList(0, i), found);
                // In "Grodzisk Maz., Warszawa" the job is in the first one. After the city there is only its quarter or its building
                case UNKNOWN -> i < first && names.get(i).length() > 2 && !addresses.contains(names.get(i));
                case IN_DOUBT, OUTSIDE -> true;
                case NOT_A_CITY -> false;
            }).boxed().toList();
            List<City> cities = places.stream().map(i -> found.get(i).city).filter(Objects::nonNull).toList();
            // "Holíč, Skalica": it is the town nearby, or the district of the first one
            boolean aTownNearby = IntStream.range(1, names.size()).anyMatch(i -> !places.contains(i) && isATownToo(found.get(i).city, found.subList(0, i)));
            List<Part> parts = places.stream().map(i -> new Part(names.get(i), found.get(i).answer == Answer.UNKNOWN ? withAMistake(names.get(i))
                    : isTheCountryOfAnother(names.get(i), found.get(i).city, found) || isOnlyByChance(names.get(i), found.get(i).city, i > first, cities) ? Found.IN_DOUBT : found.get(i))).toList();
            if (aTownNearby) {
                parts = Stream.concat(parts.stream(), Stream.of(new Part(name, Found.IN_DOUBT))).toList();
            }
            if (!parts.isEmpty()) {
                return parts;
            }
            return List.of(new Part(name, texts.isEmpty() || found.stream().anyMatch(one -> one.answer == Answer.UNKNOWN) ? withAMistake(plain) : Found.NOT_A_CITY));
        }

        Found find(String name) {
            List<Part> parts = parts(name);
            List<Found> found = parts.stream().map(Part::found).filter(one -> parts.size() == 1 || one.answer != Answer.OUTSIDE).distinct().toList();
            return found.isEmpty() ? Found.OUTSIDE : found.size() == 1 ? found.getFirst() : Found.IN_DOUBT;
        }

        /** "Świdnica, Polska" is not the village Świdnica Polska, and Ceuta has a quarter called España. Luxembourg can be the city. */
        private String withoutTheCountry(String name) {
            List<String> parts = Arrays.stream(BETWEEN_PLACES.split(name)).filter(part -> !PlainName.of(part).isEmpty()).toList();
            if (parts.size() > 1 && CAPITALS_LIKE_THEIR_COUNTRY.contains(PlainName.of(parts.getLast())) && !isACountry(parts.getFirst()) && countries.size() > 1 && countries.contains("LU")) {
                return name; // "Metz, Thionville, Luxembourg"
            }
            boolean onlyCountries = parts.stream().allMatch(CityFinder::isACountry);
            List<String> others = IntStream.range(0, parts.size()).filter(i -> !isACountry(parts.get(i))
                    || i == 0 && !onlyCountries && CAPITALS_LIKE_THEIR_COUNTRY.contains(PlainName.of(parts.get(i)))).mapToObj(parts::get).toList();
            boolean aPlaceToo = others.stream().anyMatch(part -> !THE_OFFICE.matcher(PlainName.of(part)).replaceAll(" ").isBlank());
            return others.size() == parts.size() || !aPlaceToo ? name : String.join(", ", others);
        }

        /** For the ad it is in "Vaihingen", and the job board says "Stuttgart-Vaihingen". */
        private Found inTheWordsOfThePlace(String name, Found found) {
            if (found.city == null || place == null) {
                return found;
            }
            List<Integer> cities = here(list.named(name)).stream().filter(match -> list.kind(match.place()) == Kind.DISTRICT).map(match -> list.cityOf(match.place())).toList();
            return cities.isEmpty() ? found : Arrays.stream(MORE_PLACES.split(place)).map(PlainName::of).filter(part -> part.endsWith(" " + name)).map(this::onePart)
                    .filter(whole -> whole.city != null && cities.contains(list.placeOf(whole.city.id()))).findFirst().orElse(found);
        }

        /** "Frankfurt (Oder), Germany": the first two are one name. */
        private List<String> inOne(List<String> parts) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                String first = parts.get(i);
                String second = i + 1 < parts.size() ? parts.get(i + 1) : "";
                Optional<String> both = second.isEmpty() || areLargeCities(new String[] {first, second}) ? Optional.empty() : ON_THE_RIVER.stream().map(small -> first + " " + small + second)
                        .filter(name -> named(name).stream().anyMatch(match -> list.kind(match.place()) == Kind.CITY)).findFirst();
                names.add(both.orElse(first));
                i += both.isPresent() ? 1 : 0;
            }
            return names;
        }

        /** "Roubaix-Tourcoing" are two. "Stuttgart-Vaihingen" is a part of one, and with a small second one we cannot know. */
        private Stream<String> twoCities(String name) {
            if (!name.contains("-") || onePart(PlainName.of(name)).city != null) {
                return Stream.of(name);
            }
            return IntStream.range(1, name.length() - 1).filter(i -> name.charAt(i) == '-').mapToObj(i -> List.of(name.substring(0, i), name.substring(i + 1)))
                    .filter(this::areTwoCities).findFirst().map(List::stream).orElse(Stream.of(name));
        }

        /** "Freiburg, Hamburg" is not the village Freiburg near Hamburg. */
        private boolean areLargeCities(String[] names) {
            List<Integer> cities = Arrays.stream(names).map(PlainName::of).map(this::one).filter(one -> one.city != null && one.city.population() >= A_REAL_CITY).map(one -> one.city.id()).distinct().toList();
            return cities.size() > 1;
        }

        private boolean areTwoCities(List<String> names) {
            List<Integer> cities = names.stream().map(PlainName::of).map(this::one).filter(one -> one.city != null).map(one -> list.placeOf(one.city.id())).distinct().toList();
            if (cities.size() < 2 || IntStream.range(0, 2).anyMatch(i -> list.named(PlainName.of(names.get(i))).stream().noneMatch(match -> match.place() == cities.get(i) && match.main()))) {
                return false;
            }
            int province = list.province(cities.getFirst());
            int smallest = cities.stream().mapToInt(list::population).min().orElseThrow();
            return smallest >= A_REAL_CITY || smallest >= A_REAL_TOWN && province >= 0 && province == list.province(cities.getLast());
        }

        /** "Navàs, Barcelona": Barcelona has a quarter with this name, and its province a town. */
        private boolean isATownInTheStateOf(String name, List<Found> all) {
            return named(name).stream().filter(match -> isItself(match) && weight(match) >= KNOWN_TO_MANY)
                    .anyMatch(town -> all.stream().anyMatch(other -> other.city != null && list.state(town.place()) == list.state(list.placeOf(other.city.id()))));
        }

        /** Chodov is a town, but in "Praha 4 - Chodov" it is the part of Prague. Not if the town is near the other city too: "Egkomi, Nicosia". */
        private Optional<Found> theCityOfTheQuarter(String name, City town, List<Found> all) {
            List<Match> quarters = here(list.named(name)).stream().filter(match -> list.kind(match.place()) == Kind.DISTRICT).toList();
            Optional<Found> city = quarters.isEmpty() ? Optional.empty() : all.stream().filter(other -> other.city != null && other.city != town
                    && quarters.stream().anyMatch(quarter -> list.cityOf(quarter.place()) == list.placeOf(other.city.id()))).findFirst();
            if (town == null || city.isEmpty() || town.population() >= KNOWN_TO_ALL) {
                return town == null ? city : Optional.empty();
            }
            // Stuttgart has a quarter called Vaihingen, and near it there is a town with this name
            boolean near = list.state(list.placeOf(town.id())) == list.state(list.placeOf(city.get().city.id()));
            // "Vestby, Oslo": the town has more people than the quarter
            boolean larger = quarters.stream().filter(quarter -> list.cityOf(quarter.place()) == list.placeOf(city.get().city.id())).allMatch(quarter -> weight(quarter) < town.population());
            return near || larger || town.population() >= A_REAL_CITY ? Optional.of(Found.IN_DOUBT) : city;
        }

        /** "Luxembourg - Esch-sur-Alzette": there it can be the country. */
        private static boolean isTheCountryOfAnother(String name, City city, List<Found> all) {
            return city != null && CAPITALS_LIKE_THEIR_COUNTRY.contains(name) && all.stream().anyMatch(other -> other.city != null && other.city.id() != city.id() && other.city.country().equals(city.country()));
        }

        /** "Luxembourg, Germany, France" are three countries, but "Luxembourg, Luxembourg" is a city. */
        private static boolean isOneOfTheCountries(String name, List<String> all) {
            return COUNTRIES.contains(name) && all.stream().anyMatch(other -> !other.equals(name) && COUNTRIES.contains(other));
        }

        /** In "Alcobendas, Madrid" and "Frankfurt, Brandenburg" the second one is where the first one is. Not in "Madrid, Alcobendas". */
        private boolean isTheAreaOfAnother(String name, City city, List<Found> before) {
            if (before.stream().allMatch(other -> other.city == null)) {
                return false;
            }
            // "Leudelange, Luxembourg" is not in the capital
            if (COUNTRIES.contains(name)) {
                return !city.country().equals("LU") || before.stream().anyMatch(other -> other.city != null && other.city.country().equals("LU"));
            }
            List<Integer> areas = list.named(name).stream().map(Match::place).filter(place -> list.kind(place) == Kind.REGION && isHere(place)
                    && (city.population() < KNOWN_TO_ALL || isIn(list.placeOf(city.id()), place))).toList(); // somewhere Hesse is called "Essen", but Essen is not there
            if (city.country().equals("CY") && !areas.isEmpty() && before.stream().noneMatch(other -> other.city != null && other.city.population() >= A_REAL_CITY)) {
                return true; // GeoNames has many of its towns in another district
            }
            return before.stream().map(Found::city).filter(other -> other != null && other.id() != city.id() && !PlainName.of(other.name()).matches("(?:marina|lido) (?:di )?" + name)).mapToInt(other -> list.placeOf(other.id()))
                    .anyMatch(other -> areas.stream().anyMatch(area -> isIn(other, area) && (list.state(other) == area || !isALargeCityToo(other, city)))
                            || isInTheNameOfItsArea(name, other, city) || isInTheNameOfItsArea(PlainName.of(city.name()), other, city));
        }

        /** In "Drammen, Viken" and "Vesterbro, Aalborg" one of the two is a village or a part of another city, that only by chance has this name. */
        private boolean isOnlyByChance(String name, City city, boolean afterACity, List<City> all) {
            if (city == null || all.stream().filter(city::equals).count() > 1 || all.stream().allMatch(city::equals)) {
                return false;
            }
            return named(name).stream().allMatch(match -> list.kind(match.place()) == Kind.DISTRICT) || afterACity && city.population() < A_REAL_TOWN;
        }

        /** There are two towns called Malsch, but in "Malsch, Karlsruhe" the second one is only where it is. */
        private boolean isTheAreaOfADoubt(String name, City city, List<String> before, List<Found> found) {
            List<Integer> areas = list.named(name).stream().map(Match::place).filter(place -> list.kind(place) == Kind.REGION && isHere(place)).toList();
            // In "Vaihingen, Stuttgart" it can be the quarter of the city too
            return IntStream.range(0, before.size()).filter(i -> found.get(i).answer == Answer.IN_DOUBT && named(before.get(i)).stream()
                            .noneMatch(match -> list.kind(match.place()) == Kind.DISTRICT && list.cityOf(match.place()) == list.placeOf(city.id())))
                    .anyMatch(i -> named(before.get(i)).stream().filter(match -> list.kind(match.place()) == Kind.CITY && match.place() != list.placeOf(city.id()))
                            .anyMatch(match -> areas.stream().anyMatch(area -> isIn(match.place(), area)) || isInTheNameOfItsArea(name, match.place(), city)));
        }

        private boolean isATownToo(City city, List<Found> before) {
            return city != null && WITHOUT_DISTRICTS.contains(city.country()) && city.population() >= A_LARGE_TOWN && !COUNTRIES.contains(PlainName.of(city.name()))
                    && before.stream().anyMatch(other -> other.city != null && other.city.id() != city.id() && other.city.population() >= A_LARGE_TOWN
                    && list.named(PlainName.of(city.name())).stream().noneMatch(match -> match.place() == list.state(list.placeOf(other.city.id()))));
        }

        /** "Bonn, Köln": in Germany and Finland nobody writes the district after a city, also if it has the name of another one. */
        private boolean isALargeCityToo(int city, City after) {
            return WITHOUT_PROVINCES.contains(list.country(city)) && list.population(city) >= KNOWN_TO_ALL && after.population() >= A_CITY_BY_ITSELF;
        }

        /** "Walldorf (Baden)" is in Baden-Württemberg, and "Sesto San Giovanni, Milan" in the Metropolitan City of Milan. */
        private boolean isInTheNameOfItsArea(String name, int city, City after) {
            // Not in "Sittard-Geleen", that has the names of both
            return IntStream.of(list.state(city), isALargeCityToo(city, after) ? -1 : list.province(city)).filter(area -> area >= 0).mapToObj(area -> PlainName.of(list.name(area)))
                    .anyMatch(area -> isIn(name, area) && !isIn(PlainName.of(list.name(city)), area));
        }

        private static boolean isIn(String word, String name) {
            return (" " + name + " ").contains(" " + word + " ");
        }

        /** "munich office" is "munich". Empty if nothing else is there. */
        private String withoutTheRest(String part) {
            if (named(part).stream().anyMatch(match -> list.kind(match.place()) == Kind.CITY)) {
                return part; // "Mantes-la-Ville", "Weil der Stadt"
            }
            // "17000 La Rochelle", but "3511 AB Utrecht"
            String withoutThePostCode = POST_CODE.matcher(part).replaceFirst("");
            if (!withoutThePostCode.equals(part) && named(withoutThePostCode).stream().anyMatch(match -> list.kind(match.place()) == Kind.CITY)) {
                return withoutThePostCode;
            }
            String name = THE_OFFICE.matcher(NUMBERS.matcher(part).replaceAll(" ")).replaceAll(" ").strip().replaceAll(" +", " ");
            return name.equals(part) ? name : BEFORE_IT.matcher(name).replaceFirst("");
        }

        private static final Set<String> WITH_NUMBERS = Set.of("Prague", "Vienna", "Paris", "Lyon", "Marseille", "Dublin", "Budapest", "Brussels", "Zurich", "Bratislava",
                "Košice", "Milan", "Brno", "Ostrava", "Pilsen", "Liberec", "Bucharest", "Winterthur");

        /** Germering and Unterföhring are towns, not streets like the "Mittlerer Ring". */
        private boolean isAStreet(String part) {
            int where = part.indexOf(" an der ");
            if (where > 0 && one(part.substring(0, where)).answer != Answer.UNKNOWN) {
                return false; // "Weinheim an der Bergstraße"
            }
            Matcher street = A_STREET.matcher(part);
            // "Neustadt an der Weinstraße"
            return street.find() && (A_HOUSE.matcher(part).find() || here(list.named(part)).stream().noneMatch(match -> isItself(match) && weight(match) >= KNOWN_TO_MANY)) && named(part.substring(part.lastIndexOf(' ', street.start()) + 1, street.end()).strip()).stream()
                    .noneMatch(match -> isItself(match) && weight(match) >= KNOWN_TO_MANY);
        }

        /** Also with a part of the city after it, "zurich oerlikon", or one or two letters, "20121 Milano MI" and "Copenhagen K". */
        private Found onePart(String plain) {
            Found found = one(plain);
            for (int space = plain.indexOf(' '); found.answer == Answer.UNKNOWN && space > 0; space = plain.indexOf(' ', space + 1)) {
                Found city = one(plain.substring(0, space));
                String rest = plain.substring(space + 1);
                String before = plain.substring(0, space);
                // "Romania Bucharest Office", "PT Porto"
                if (COUNTRIES.contains(before) || before.length() == 2 && countries.contains(before.toUpperCase(Locale.ROOT))) {
                    Found after = one(rest);
                    if (after.city != null) {
                        return after;
                    }
                }
                if (city.city != null && (COUNTRIES.contains(rest) || rest.equals(before) || rest.length() <= 2 && !PlainName.of(city.city.name()).startsWith(plain.substring(0, space) + " ") || here(list.named(rest)).stream()
                        .anyMatch(match -> list.kind(match.place()) == Kind.DISTRICT && list.cityOf(match.place()) == list.placeOf(city.city.id())
                                || list.kind(match.place()) == Kind.REGION && isIn(list.placeOf(city.city.id()), match.place())))) {
                    return city;
                }
            }
            Matcher near = NEAR_ANOTHER.matcher(plain);
            if (found.answer == Answer.UNKNOWN && near.matches()) {
                Found city = one(near.group(1));
                if (city.city != null) {
                    return city;
                }
            }
            return found.answer == Answer.UNKNOWN ? withShortWords(plain) : found;
        }

        /** "Ústí n. Orl.", "Pruszcz Gd.", "Havl. Brod", "Vila Franca Xira": only one town has these words. */
        private Found withShortWords(String plain) {
            String[] words = OF_THE.matcher(plain).replaceAll(" ").split(" ");
            if (words.length < 2 || words[0].length() < 4) {
                return Found.UNKNOWN;
            }
            List<String> names = list.namesFrom(words[0]).filter(name -> {
                String[] full = OF_THE.matcher(name).replaceAll(" ").split(" ");
                return full.length == words.length && IntStream.range(0, words.length).allMatch(i -> full[i].startsWith(words[i]));
            }).toList();
            List<Match> cities = names.stream().flatMap(name -> here(list.named(name)).stream()).filter(this::isItself).toList();
            return cities.stream().map(Match::place).distinct().count() == 1 && weight(cities.getFirst()) >= KNOWN_TO_MANY
                    ? new Found(Answer.FOUND, list.city(cities.getFirst().place())) : Found.UNKNOWN;
        }

        private Found one(String plain) {
            if (plain.isEmpty()) {
                return Found.UNKNOWN;
            }
            if (NOWHERE.contains(plain) || COUNTRIES.contains(plain) && here(list.named(plain)).stream().noneMatch(match -> list.kind(match.place()) == Kind.CITY && weight(match) >= A_REAL_CITY)) {
                return Found.NOT_A_CITY;
            }
            List<Match> matches = named(plain);
            if (matches.isEmpty()) {
                boolean aRegion = here(list.named(PlainName.regionInFull(plain))).stream().anyMatch(match -> list.kind(match.place()) == Kind.REGION);
                return aRegion || WIDER.matcher(plain).find() || COUNTRIES.contains(plain) ? Found.NOT_A_CITY : Found.UNKNOWN;
            }
            return choose(plain, matches);
        }

        /** With this name, in one of the countries of the job. If nothing has it, with the abbreviations in full. */
        private List<Match> named(String plain) {
            List<Match> found = here(list.named(plain));
            if (found.isEmpty()) {
                found = PlainName.inFull(plain).stream().flatMap(full -> here(list.named(full)).stream()).distinct().toList();
            }
            String shorter = PlainName.withoutSmallWords(plain);
            return found.isEmpty() && !shorter.equals(plain) ? here(list.named(shorter)) : found;
        }

        private List<Match> here(List<Match> matches) {
            return matches.stream().filter(match -> isHere(match.place())).toList();
        }

        private boolean isHere(int place) {
            String country = list.country(place);
            return countries.contains(country) || anywhere && AllowedCountries.CODES.contains(country);
        }

        private Found choose(String plain, List<Match> matches) {
            List<Match> cities = matches.stream().filter(match -> list.kind(match.place()) != Kind.REGION).toList();
            // The Sauerland, and not the part of Wiesbaden with this name
            boolean onlySmallParts = matches.stream().anyMatch(match -> match.main() && list.kind(match.place()) == Kind.REGION)
                    && cities.stream().allMatch(match -> list.kind(match.place()) == Kind.DISTRICT && weight(match) < KNOWN_TO_MANY);
            if (cities.isEmpty() || onlySmallParts) {
                return Found.NOT_A_CITY;
            }
            List<Match> inTheRegion = cities.stream().filter(match -> isInTheRegion(match.place(), plain, false)).toList();
            Match largest = cities.stream().max(Comparator.comparingInt(this::weight)).orElseThrow();
            if (inTheRegion.isEmpty()) {
                inTheRegion = cities.stream().filter(match -> isInTheRegion(match.place(), plain, true) && (weight(match) >= KNOWN_TO_MANY || weight(largest) < KNOWN_TO_MANY)).toList();
                // "Ferrara, Verona": the city, or the village near Verona?
                if (!inTheRegion.isEmpty() && !inTheRegion.contains(largest) && (isItself(largest) || weight(largest) >= KNOWN_TO_ALL)
                        && inTheRegion.stream().allMatch(match -> weight(largest) > (long) MUCH_LARGER * weight(match))) {
                    return Found.IN_DOUBT;
                }
            }
            if (inTheRegion.isEmpty()) {
                inTheRegion = cities.stream().filter(match -> list.state(match.place()) >= 0 && statesOfThePostCode.contains(list.name(list.state(match.place())))).toList();
            }
            List<Match> possible = inTheRegion.isEmpty() ? cities : inTheRegion;
            // Salamanca is also a part of Madrid, and "Padova" of Milan
            int town = possible.stream().filter(this::isItself).mapToInt(this::weight).max().orElse(0);
            int quarter = possible.stream().filter(match -> match.main() && list.kind(match.place()) == Kind.DISTRICT).mapToInt(this::weight).max().orElse(0);
            if (town >= KNOWN_TO_MANY && town < A_REAL_CITY && quarter >= (long) MUCH_LARGER * town) {
                possible = possible.stream().filter(match -> list.kind(match.place()) == Kind.DISTRICT).toList(); // Berchem and Deurne are in Antwerp
            } else if (town >= KNOWN_TO_MANY && quarter > town && town < A_REAL_CITY) {
                return Found.IN_DOUBT;
            } else if (town >= KNOWN_TO_MANY) {
                possible = possible.stream().filter(match -> list.kind(match.place()) != Kind.DISTRICT).toList();
            }
            Match best = possible.stream().max(Comparator.comparingInt(this::weight).thenComparing(Match::main)).orElseThrow();
            // Freiburg is Freiburg im Breisgau, but Clermont can be the town and not Clermont-Ferrand
            boolean itsOwnName = best.main() || PlainName.of(list.name(best.place())).startsWith(plain + " ")
                    && possible.stream().noneMatch(other -> isItself(other) && weight(other) >= A_REAL_TOWN);
            boolean obvious = possible.stream().filter(other -> list.cityOf(other.place()) != list.cityOf(best.place()))
                    .allMatch(other -> (itsOwnName || !isItself(other)) && weight(best) >= KNOWN_TO_ALL && weight(best) >= LARGER * weight(other)
                            || weight(best) >= (long) MUCH_LARGER * Math.max(weight(other), KNOWN_TO_MANY) && (itsOwnName || !isItself(other) || weight(other) < KNOWN_TO_MANY)
                            || best.main() && !other.main() && weight(best) > 2 * weight(other));
            if (!obvious) {
                return Found.IN_DOUBT;
            }
            // There is a village Wil in Aargau, but the list has only the town in the canton of St. Gallen
            boolean elsewhere = inTheRegion.isEmpty() && weight(best) < KNOWN_TO_ALL && regions.stream()
                    .anyMatch(region -> !region.alsoACity && region.before.contains(plain) && region.places.stream().noneMatch(area -> isIn(best.place(), area))
                            && region.places.stream().anyMatch(area -> isIn(area, area)));
            if (elsewhere) {
                return Found.IN_DOUBT;
            }
            if (list.kind(best.place()) == Kind.OUTSIDE) {
                return Found.OUTSIDE;
            }
            // "Limburg, België" and "Kreta" are regions, and only in another language the name of a city
            boolean onlyInAnotherLanguage = !best.main() && matches.stream().map(Match::place).anyMatch(area -> list.kind(area) == Kind.REGION
                    && list.population(area) > (long) MUCH_LARGER * weight(best) && list.named(PlainName.of(list.name(best.place()))).stream().noneMatch(match -> match.place() == area));
            boolean aRegionToo = inTheRegion.isEmpty() && matches.stream().anyMatch(match -> isTheStateOfAnotherCity(match.place(), best.place()));
            return aRegionToo || onlyInAnotherLanguage && inTheRegion.isEmpty() ? Found.NOT_A_CITY : new Found(Answer.FOUND, list.city(list.cityOf(best.place())));
        }

        /** "Brandenburg" is the state, not the city with its name. Zug is the main city of its canton: there the city wins. */
        private boolean isTheStateOfAnotherCity(int region, int city) {
            return list.kind(region) == Kind.REGION && list.state(region) == region && list.population(city) * 25L < list.population(region);
        }

        /** Not by its name in another language: for somebody "Mirano" is Milan, but it is also a town. */
        private boolean isItself(Match match) {
            return match.main() && list.kind(match.place()) == Kind.CITY;
        }

        private boolean isIn(int place, int region) {
            return list.state(place) == region || list.province(place) == region;
        }

        private int weight(Match match) {
            return list.population(match.place());
        }

        /** One letter wrong, missing or too many after the first one, and only one place that can be meant. */
        private Found withAMistake(String plain) {
            boolean aShortName = list.namesFrom(plain + " ").flatMap(name -> here(list.named(name)).stream())
                    .anyMatch(match -> list.kind(match.place()) == Kind.CITY && weight(match) >= KNOWN_TO_ALL); // "Reggio", without what comes after it
            if (plain.length() < LONG_ENOUGH_FOR_A_MISTAKE || aShortName) {
                return Found.UNKNOWN;
            }
            List<Found> near = list.namesFrom(plain.substring(0, 1)).filter(name -> Mistakes.isOne(plain, name))
                    .filter(name -> here(list.named(name)).stream().anyMatch(match -> list.kind(match.place()) == Kind.CITY)).map(name -> choose(name, here(list.named(name)))).distinct().toList();
            return near.size() == 1 && near.getFirst().answer == Answer.FOUND && near.getFirst().city.population() >= KNOWN_TO_ALL ? near.getFirst() : Found.UNKNOWN;
        }
    }
}
