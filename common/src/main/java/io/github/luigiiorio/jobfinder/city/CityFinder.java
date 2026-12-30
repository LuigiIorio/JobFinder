package io.github.luigiiorio.jobfinder.city;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    /** A mistake in a short name makes another name. */
    private static final int LONG_ENOUGH_FOR_A_MISTAKE = 6;

    /** A mistake in the name of a small town makes the name of another one, or of a town that we do not know. */
    private static final int KNOWN_TO_ALL = 100_000;

    /** "Munich area", "Greater Munich", "Province of Milan": wider than the city. */
    private static final Pattern WIDER = Pattern.compile("(?:^| )(?:greater|metropolitan|metro|area|region|province|county|raum|umland|grossraum|landkreis|kreis"
            + "|umgebung|and surroundings|provincia|regione|hinterland|provincie|regio|agglomeration|wojewodztwo|departement|oblast)(?: |$)");
    /** "Paris 9e", "9th arrondissement of Paris", "Lyon 03", "20121 Milano": the city without the number. */
    private static final Pattern NUMBERS = Pattern.compile("(?:^| )(?:(?:d|a|nl|ch|f|i|b|l|sk|cz|pl|se|dk) (?=\\d))?[a-z]{0,2}\\d[\\d ]*(?:e|er|eme|th|st|nd|rd|arrondissement|[a-z]{2}(?= [a-z]{3}))?(?= |$)|\\barrondissement(?: (?:of|de))?\\b|\\bcedex\\b");
    /** "Berlin office", "Metzingen HQ". */
    private static final Pattern THE_OFFICE = Pattern.compile("(?:^| )(?:in office|on site|home ?office|office|offices|headquart?ers?|hq|hub|site|campus|city|stadt|centre|center|remote(?: from)?|hybrid|onsite"
            + "|kommune?|gemeente|gemeinde|gmina|comune|municipality|ville|stad|гр|град)(?= |$)");
    /** What is left before the name: "Hybrid in Berlin", "Comune di Milano". */
    private static final Pattern BEFORE_IT = Pattern.compile("^(?:based in|in|of|di|de) ");
    /** "Ismaning bei München" is Ismaning. */
    private static final Pattern NEAR_ANOTHER = Pattern.compile("^(.+?) (?:bei|nahe|near|close) .+$");
    /** Words that a small village has as its name too. */
    private static final Set<String> NOWHERE = Set.of("any", "all", "eu", "nord", "sud", "ost", "ouest", "west", "est", "north", "south", "east");
    /** The longest true ones are lists of offices. */
    private static final int LONGEST = 300;
    /** Streets have the names of places, and places the names of streets. */
    private static final Pattern A_STREET = Pattern.compile("(?:strasse|str|allee|platz|gasse|weg|ring|damm|ufer|straat|laan|plein|gade|vej|gatan|katu|tie)(?= |$)|^(?:via|viale|piazza|corso|rue|avenue|boulevard|place"
            + "|calle|carrer|avenida|plaza|rua|praca|ulica|ul|aleja|al|street|road|bulevardul|strada) ");
    private static final Pattern BETWEEN_PLACES = Pattern.compile("[,;|/()]| - ");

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

    private CityFinder() {
    }

    private static Set<String> countries() {
        List<Locale> languages = Stream.of("bg cs da de el en es et fi fr ga hr hu is it lt lv mt nl no pl pt ro sk sl sv".split(" ")).map(Locale::of).toList();
        return AllowedCountries.CODES.stream().flatMap(code -> languages.stream().map(language -> PlainName.of(Locale.of("", code).getDisplayCountry(language))))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** The city with this number, empty if it is not one of the list. */
    public static Optional<City> byId(int id) {
        CityList list = CityList.all();
        int place = list.placeOf(id);
        boolean aCity = place >= 0 && (list.kind(place) == Kind.CITY || list.kind(place) == Kind.HAMLET);
        return aCity ? Optional.of(list.city(place)) : Optional.empty();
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
        String start = name.length() > LONGEST ? name.substring(0, LONGEST) : name;
        return new Search(start, countries, place).find(start);
    }

    /** If the list has a place with exactly this name: "Bolzano/Bozen", but not "Berlin/Munich". */
    public static boolean isOneName(String name, Collection<String> countries) {
        return name.length() <= LONGEST && new Search(name, countries, null).one(PlainName.of(name)).answer != Answer.UNKNOWN;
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
        /** The regions named in the place: the name -> their numbers in the list. */
        private final Map<String, List<Integer>> regions;

        Search(String name, Collection<String> countries, String place) {
            this.countries = countries;
            this.anywhere = countries.isEmpty() || countries.contains(AllowedCountries.ANYWHERE);
            this.regions = regionsIn(place == null ? name : name + "," + place);
        }

        private Map<String, List<Integer>> regionsIn(String place) {
            return Arrays.stream(place.split("[,;|/()\\n]| - ")).map(PlainName::of).filter(part -> !part.isEmpty()).distinct().collect(Collectors.toMap(part -> part,
                    part -> list.named(part).stream().map(Match::place).filter(found -> list.kind(found) == Kind.REGION && isHere(found)).toList()));
        }

        /** "Brandenburg, Germany" does not say that Brandenburg is in Brandenburg: the name itself is not a region here. */
        private boolean isInTheRegion(int place, String name) {
            return regions.entrySet().stream().anyMatch(region -> !region.getKey().equals(name) && region.getValue().stream().anyMatch(area -> isIn(place, area)));
        }

        Found find(String name) {
            String plain = PlainName.of(name);
            Found whole = one(plain);
            // "Bolzano/Bozen" is also the name of a province, and "Praha 4" the one of an area
            String[] written = BETWEEN_PLACES.split(name);
            if (whole.answer != Answer.UNKNOWN && (whole.answer != Answer.NOT_A_CITY || written.length < 2 && !NUMBERS.matcher(plain).find() && !THE_OFFICE.matcher(plain).find())) {
                return whole;
            }
            // "Kreuzberg, Berlin", "Monza (MB)", "Via Roma 5, 20121 Milano": every part that is a city must be the same one
            List<String> texts = Arrays.stream(written).map(PlainName::of).filter(part -> !part.isEmpty() && !isAStreet(part))
                    .map(Search::withoutTheRest).toList();
            List<String> parts = texts.stream().filter(part -> !part.isEmpty()).toList();
            List<Found> alone = parts.stream().map(this::onePart).toList();
            List<Found> found = IntStream.range(0, parts.size()).mapToObj(i -> theCityOfTheQuarter(parts.get(i), alone).orElse(alone.get(i))).toList();
            List<City> cities = IntStream.range(0, parts.size()).filter(i -> found.get(i).city != null && !isTheAreaOfAnother(parts.get(i), found.get(i).city, found))
                    .mapToObj(i -> found.get(i).city).distinct().toList();
            boolean inDoubt = found.stream().anyMatch(part -> part.answer == Answer.IN_DOUBT);
            if (cities.size() == 1 && !inDoubt) {
                return new Found(Answer.FOUND, cities.getFirst());
            }
            if (!cities.isEmpty() || inDoubt) {
                return Found.IN_DOUBT;
            }
            if (found.stream().anyMatch(part -> part.answer == Answer.OUTSIDE)) {
                return Found.OUTSIDE;
            }
            boolean onlyOtherWords = parts.isEmpty() && !texts.isEmpty() || whole.answer == Answer.NOT_A_CITY || found.stream().anyMatch(part -> part.answer == Answer.NOT_A_CITY);
            return onlyOtherWords ? Found.NOT_A_CITY : withAMistake(plain);
        }

        /** Chodov is a town, but in "Praha 4 - Chodov" it is the part of Prague. */
        private Optional<Found> theCityOfTheQuarter(String name, List<Found> all) {
            List<Match> quarters = here(list.named(name)).stream().filter(match -> list.kind(match.place()) == Kind.DISTRICT).toList();
            return quarters.isEmpty() ? Optional.empty() : all.stream().filter(other -> other.city != null
                    && quarters.stream().anyMatch(quarter -> list.cityOf(quarter.place()) == list.placeOf(other.city.id()))).findFirst();
        }

        /** In "Alcobendas, Madrid" and "Frankfurt, Brandenburg" the second one is where the first one is. */
        private boolean isTheAreaOfAnother(String name, City city, List<Found> all) {
            List<Integer> areas = list.named(name).stream().map(Match::place).filter(place -> list.kind(place) == Kind.REGION && isHere(place)).toList();
            return all.stream().map(Found::city).filter(other -> other != null && other.id() != city.id()).mapToInt(other -> list.placeOf(other.id()))
                    .anyMatch(other -> areas.stream().anyMatch(area -> isIn(other, area)) || isTheStartOfItsState(name, other));
        }

        /** "Walldorf (Baden)" is in Baden-Württemberg. */
        private boolean isTheStartOfItsState(String name, int city) {
            return list.state(city) >= 0 && PlainName.of(list.name(list.state(city))).startsWith(name + " ");
        }

        /** "munich office" is "munich". Empty if nothing else is there. */
        private static String withoutTheRest(String part) {
            String name = THE_OFFICE.matcher(NUMBERS.matcher(part).replaceAll(" ")).replaceAll(" ").strip().replaceAll(" +", " ");
            return name.equals(part) ? name : BEFORE_IT.matcher(name).replaceFirst("");
        }

        /** Germering and Unterföhring are towns, not streets like the "Mittlerer Ring". */
        private boolean isAStreet(String part) {
            Matcher street = A_STREET.matcher(part);
            return street.find() && named(part.substring(part.lastIndexOf(' ', street.start()) + 1, street.end()).strip()).stream()
                    .noneMatch(match -> isItself(match) && weight(match) >= KNOWN_TO_MANY);
        }

        /** Also with a part of the city after it, "zurich oerlikon", or one or two letters, "20121 Milano MI" and "Copenhagen K". */
        private Found onePart(String plain) {
            Found found = one(plain);
            for (int space = plain.indexOf(' '); found.answer == Answer.UNKNOWN && space > 0; space = plain.indexOf(' ', space + 1)) {
                Found city = one(plain.substring(0, space));
                String rest = plain.substring(space + 1);
                if (city.city != null && (rest.length() <= 2 || here(list.named(rest)).stream()
                        .anyMatch(match -> list.kind(match.place()) == Kind.DISTRICT && list.cityOf(match.place()) == list.placeOf(city.city.id())))) {
                    return city;
                }
            }
            Matcher near = NEAR_ANOTHER.matcher(plain);
            if (found.answer == Answer.UNKNOWN && near.matches()) {
                Found city = one(near.group(1));
                return city.city != null ? city : found;
            }
            return found;
        }

        private Found one(String plain) {
            if (plain.isEmpty()) {
                return Found.UNKNOWN;
            }
            if (NOWHERE.contains(plain)) {
                return Found.NOT_A_CITY;
            }
            List<Match> matches = named(plain);
            if (matches.isEmpty()) {
                return WIDER.matcher(plain).find() || COUNTRIES.contains(plain) ? Found.NOT_A_CITY : Found.UNKNOWN;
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
            if (cities.isEmpty()) {
                return Found.NOT_A_CITY;
            }
            List<Match> inTheRegion = cities.stream().filter(match -> isInTheRegion(match.place(), plain)).toList();
            List<Match> possible = inTheRegion.isEmpty() ? cities : inTheRegion;
            // Salamanca is also a part of Madrid, and "Padova" of Milan
            if (possible.stream().anyMatch(match -> isItself(match) && weight(match) >= KNOWN_TO_MANY)) {
                possible = possible.stream().filter(match -> list.kind(match.place()) != Kind.DISTRICT).toList();
            }
            Match best = possible.stream().max(Comparator.comparingInt(this::weight).thenComparing(Match::main)).orElseThrow();
            boolean itsOwnName = best.main() || PlainName.of(list.name(best.place())).startsWith(plain + " ");
            boolean obvious = possible.stream().filter(other -> list.cityOf(other.place()) != list.cityOf(best.place()))
                    .allMatch(other -> (itsOwnName || !isItself(other)) && weight(best) >= KNOWN_TO_ALL && weight(best) >= LARGER * weight(other)
                            || weight(best) >= (long) MUCH_LARGER * Math.max(weight(other), KNOWN_TO_MANY) && (itsOwnName || !isItself(other) || weight(other) < KNOWN_TO_MANY)
                            || best.main() && !other.main() && weight(best) > 2 * weight(other));
            if (!obvious) {
                return Found.IN_DOUBT;
            }
            if (list.kind(best.place()) == Kind.OUTSIDE) {
                return Found.OUTSIDE;
            }
            boolean aRegionToo = inTheRegion.isEmpty() && matches.stream().anyMatch(match -> isTheStateOfAnotherCity(match.place(), best.place()));
            return aRegionToo ? Found.NOT_A_CITY : new Found(Answer.FOUND, list.city(list.cityOf(best.place())));
        }

        /** "Brandenburg" is the state, not the city with its name. Zug is the main city of its canton: there the city wins. */
        private boolean isTheStateOfAnotherCity(int region, int city) {
            return list.kind(region) == Kind.REGION && list.state(region) == region && list.population(city) * 20L < list.population(region);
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
            if (plain.length() < LONG_ENOUGH_FOR_A_MISTAKE) {
                return Found.UNKNOWN;
            }
            List<Found> near = list.namesFrom(plain.substring(0, 1)).filter(name -> Mistakes.isOne(plain, name))
                    .filter(name -> !here(list.named(name)).isEmpty()).map(name -> choose(name, here(list.named(name)))).distinct().toList();
            return near.size() == 1 && near.getFirst().answer == Answer.FOUND && near.getFirst().city.population() >= KNOWN_TO_ALL ? near.getFirst() : Found.UNKNOWN;
        }
    }
}
