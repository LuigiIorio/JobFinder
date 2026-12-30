package io.github.luigiiorio.jobfinder.city;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.city.CityList.Kind;
import io.github.luigiiorio.jobfinder.city.CityList.Match;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Which city a name is, in any language: "Milano", "Mailand" and "Μιλάνο" are the same one. A name can be the one of many places, and
 * then the country and the region decide. If there is still a doubt there is no answer: a wrong city is worse than none.
 */
public final class CityFinder {

    /** Berlin has 3.4 million people, and the village with the same name 520: nobody means the village. */
    private static final int MUCH_LARGER = 10;
    /** Under this many people two places are both small, and none of the two is the obvious one. */
    private static final int KNOWN_TO_MANY = 1_000;
    /** A mistake in a short name makes another name. */
    private static final int LONG_ENOUGH_FOR_A_MISTAKE = 6;

    /** "Munich area", "Greater Munich", "Province of Milan": wider than the city. */
    private static final Pattern WIDER = Pattern.compile("(?:^| )(?:greater|metropolitan|metro|area|region|province|county|raum|umland|grossraum|landkreis|kreis"
            + "|umgebung|and surroundings|provincia|regione|hinterland|provincie|regio|agglomeration|wojewodztwo|departement|oblast)(?: |$)");
    /** "Paris 9e", "9th arrondissement of Paris", "Lyon 03", "20121 Milano": the city without the number. */
    private static final Pattern NUMBERS = Pattern.compile("(?:^| )(?:(?:d|a|nl|ch|f|i|b|l|sk|cz|pl|se|dk) (?=\\d))?[a-z]{0,2}\\d[\\d ]*(?:e|er|eme|th|st|nd|rd|arrondissement|[a-z]{2} (?=[a-z]{3}))?(?= |$)|\\barrondissement(?: (?:of|de))?\\b|\\bcedex\\b");
    /** "Berlin office", "Metzingen HQ". */
    private static final Pattern THE_OFFICE = Pattern.compile("(?:^| )(?:office|offices|headquarters|headquarter|hq|hub|site|campus|city|stadt|centre|center|remote|hybrid|onsite)(?= |$)");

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
        return new Search(name, countries, place).find(name);
    }

    /** One search: it knows where the job can be. */
    private static final class Search {

        private final CityList list = CityList.all();
        private final Collection<String> countries;
        private final boolean anywhere;
        /** The regions named in the place, as numbers of the list. */
        private final List<Integer> regions;

        Search(String name, Collection<String> countries, String place) {
            this.countries = countries;
            this.anywhere = countries.isEmpty() || countries.contains(AllowedCountries.ANYWHERE);
            this.regions = regionsIn(place == null ? name : name + "," + place, PlainName.of(name));
        }

        /** "Brandenburg, Germany" does not say that Brandenburg is in Brandenburg: the name itself is not a region here. */
        private List<Integer> regionsIn(String place, String name) {
            return Arrays.stream(place.split("[,;|/()\\n]| - ")).map(PlainName::of).filter(part -> !part.isEmpty() && !part.equals(name))
                    .flatMap(part -> list.named(part).stream()).map(Match::place).filter(found -> list.kind(found) == Kind.REGION && isHere(found)).toList();
        }

        Found find(String name) {
            Found whole = one(PlainName.of(name), true);
            // "Bolzano/Bozen" is also the name of a province
            String[] written = name.split("[,;|/()]| - ");
            if (whole.answer != Answer.UNKNOWN && (whole.answer != Answer.NOT_A_CITY || written.length < 2)) {
                return whole;
            }
            // "Kreuzberg, Berlin", "Monza (MB)", "Via Roma 5, 20121 Milano": every part that is a city must be the same one
            List<Found> parts = Arrays.stream(written).map(PlainName::of).filter(part -> !part.isEmpty())
                    .flatMap(part -> withoutTheRest(part).stream()).map(part -> one(part, false)).filter(found -> found.answer != Answer.UNKNOWN).toList();
            List<City> cities = parts.stream().map(Found::city).filter(city -> city != null).distinct().toList();
            if (cities.size() == 1 && parts.stream().noneMatch(found -> found.answer == Answer.IN_DOUBT)) {
                return new Found(Answer.FOUND, cities.getFirst());
            }
            if (cities.isEmpty() && parts.stream().anyMatch(found -> found.answer == Answer.OUTSIDE)) {
                return Found.OUTSIDE;
            }
            return !cities.isEmpty() || parts.stream().anyMatch(found -> found.answer == Answer.IN_DOUBT) ? Found.IN_DOUBT
                    : !parts.isEmpty() ? Found.NOT_A_CITY : withAMistake(PlainName.of(name));
        }

        /** "munich office" is "munich". Nothing if the text is an address or a wider area. */
        private static List<String> withoutTheRest(String part) {
            String city = THE_OFFICE.matcher(NUMBERS.matcher(part).replaceAll(" ")).replaceAll(" ").strip().replaceAll(" +", " ");
            return city.isEmpty() ? List.of() : List.of(city);
        }

        private Found one(String plain, boolean asWritten) {
            if (plain.isEmpty()) {
                return Found.UNKNOWN;
            }
            List<Match> matches = named(plain);
            if (matches.isEmpty()) {
                return WIDER.matcher(plain).find() || isACountry(plain) ? Found.NOT_A_CITY : Found.UNKNOWN;
            }
            return choose(matches);
        }

        private boolean isACountry(String plain) {
            return AllowedCountries.CODES.stream().anyMatch(code -> PlainName.of(AllowedCountries.nameOf(code)).equals(plain));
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

        private Found choose(List<Match> matches) {
            List<Match> cities = matches.stream().filter(match -> list.kind(match.place()) != Kind.REGION).toList();
            if (cities.isEmpty()) {
                return Found.NOT_A_CITY;
            }
            List<Match> inTheRegion = cities.stream().filter(match -> regions.stream().anyMatch(region -> isIn(match.place(), region))).toList();
            List<Match> possible = inTheRegion.isEmpty() ? cities : inTheRegion;
            Match best = possible.stream().max(Comparator.comparingInt(this::weight).thenComparing(Match::main)).orElseThrow();
            boolean obvious = possible.stream().filter(other -> list.cityOf(other.place()) != list.cityOf(best.place()))
                    .allMatch(other -> weight(best) >= (long) MUCH_LARGER * Math.max(weight(other), KNOWN_TO_MANY)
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
            List<Found> near = list.namesFrom(plain.substring(0, 1)).filter(name -> Mistakes.isOne(plain, name)).map(name -> here(list.named(name)))
                    .filter(matches -> !matches.isEmpty()).map(this::choose).distinct().toList();
            return near.size() == 1 && near.getFirst().answer == Answer.FOUND && near.getFirst().city.population() >= KNOWN_TO_MANY ? near.getFirst() : Found.UNKNOWN;
        }
    }
}
