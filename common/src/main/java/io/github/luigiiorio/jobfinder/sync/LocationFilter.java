package io.github.luigiiorio.jobfinder.sync;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Cheap check on the location: can an EU citizen work there without a visa? See AllowedCountries.
 * A posting is dropped only if its location is clearly outside. When in doubt ("Remote", "EMEA", an unknown
 * town) it passes, because the analysis checks the full text later.
 */
public final class LocationFilter {

    private static final int FLAGS =
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    /** Regions that include allowed countries, other names of the countries, and the cities found in the postings. */
    private static final String ALLOWED_PLACES = String.join("|",
            "europe", "european union", "eu", "eea", "emea", "cet", "dach", "nordics", "benelux", "cee", "iberia",
            "czech republic", "deutschland", "österreich", "italia", "españa", "suisse", "schweiz", "nederland",
            "berlin", "munich", "münchen", "hamburg", "cologne", "köln", "frankfurt", "stuttgart", "düsseldorf",
            "dusseldorf", "leipzig", "karlsruhe", "dresden", "hannover", "nuremberg", "nürnberg", "bonn", "bochum",
            "paris", "lyon", "bordeaux", "toulouse", "nantes", "montpellier", "lille", "grenoble", "marseille",
            "amsterdam", "rotterdam", "utrecht", "eindhoven", "the hague", "den haag", "delft",
            "madrid", "barcelona", "valencia", "málaga", "malaga", "seville", "sevilla", "bilbao",
            "milan", "milano", "rome", "roma", "turin", "torino", "bologna",
            "lisbon", "lisboa", "porto(?! alegre)", "braga", "coimbra",
            "dublin", "cork", "galway", "limerick",
            "warsaw", "warszawa", "krakow", "kraków", "cracow", "wroclaw", "wrocław", "gdansk", "gdańsk", "poznan",
            "poznań", "katowice", "lodz", "łódź",
            "stockholm", "gothenburg", "göteborg", "malmö", "malmo", "copenhagen", "københavn", "aarhus",
            "oslo", "trondheim", "bergen", "helsinki", "espoo", "tampere", "oulu", "reykjavik", "reykjavík",
            "zurich", "zürich", "geneva", "genève", "lausanne", "bern", "basel", "zug",
            "vienna", "wien", "graz", "linz", "brussels", "ghent", "gent", "antwerp", "leuven",
            "prague", "praha", "brno", "bratislava", "budapest", "bucharest", "cluj", "iasi", "timisoara",
            "sofia", "zagreb", "ljubljana", "athens", "thessaloniki", "limassol", "nicosia",
            "tallinn", "tartu", "riga", "vilnius", "kaunas");

    /** Regions, other names of the countries, and cities outside the allowed countries. */
    private static final String OUTSIDE_PLACES = String.join("|",
            "uk", "great britain", "england", "scotland", "wales", "northern ireland",
            "london", "manchester", "edinburgh", "glasgow", "bristol", "cambridge", "oxford", "leeds", "cardiff",
            "belfast", "birmingham", "liverpool", "newcastle", "nottingham", "sheffield", "brighton",
            "us", "usa", "u\\.s\\.a?\\.?", "usca", "north america", "americas?", "amer", "latam", "apac", "asia",
            "middle east", "mena",
            "new york", "nyc", "san francisco", "bay area", "silicon valley", "los angeles", "palo alto",
            "mountain view", "san mateo", "san jose", "san diego", "sunnyvale", "menlo park", "santa monica",
            "seattle", "bellevue", "austin", "dallas", "houston", "boston", "chicago", "denver", "atlanta", "miami",
            "philadelphia", "pittsburgh", "detroit", "phoenix", "raleigh", "salt lake city", "washington",
            "toronto", "vancouver", "montreal", "montréal", "ontario", "ottawa", "calgary", "quebec", "québec",
            "brasil", "s[ãa]o paulo", "rio de janeiro", "porto alegre", "mexico city", "bogot[áa]", "medell[íi]n", "buenos aires",
            "santiago(?! de compostela)", "lima", "montevideo",
            "bangalore", "bengaluru", "hyderabad", "mumbai", "pune", "gurgaon", "gurugram", "delhi", "noida", "chennai", "jaipur",
            "tokyo", "osaka", "shanghai", "beijing", "shenzhen", "hong kong", "taipei", "korea", "seoul", "bangkok",
            "hanoi", "ho chi minh city", "jakarta", "kuala lumpur", "manila", "sydney", "melbourne", "brisbane",
            "auckland",
            "tel aviv", "herzliya", "haifa", "jerusalem", "uae", "dubai", "abu dhabi", "ksa", "riyadh", "doha",
            "turkey", "istanbul", "ankara", "izmir", "cairo", "cape town", "johannesburg", "lagos", "nairobi",
            "casablanca", "belgrade", "novi sad", "kyiv", "kiev", "lviv", "skopje", "kosovo", "pristina", "sarajevo",
            "tirana", "tbilisi", "yerevan", "almaty", "moscow");

    private static final String US_STATES = String.join("|",
            "alabama", "alaska", "arizona", "arkansas", "california", "colorado", "connecticut", "delaware", "florida",
            "georgia", "hawaii", "idaho", "illinois", "indiana", "iowa", "kansas", "kentucky", "louisiana", "maine",
            "maryland", "massachusetts", "michigan", "minnesota", "mississippi", "missouri", "montana", "nebraska",
            "nevada", "new hampshire", "new jersey", "new mexico", "north carolina", "north dakota", "ohio",
            "oklahoma", "oregon", "pennsylvania", "rhode island", "south carolina", "south dakota", "tennessee",
            "texas", "utah", "vermont", "virginia", "west virginia", "wisconsin", "wyoming");

    /** Capital letters only. Without DE and MT: they are more often Germany and Malta than Delaware and Montana. */
    private static final String US_STATE_CODES = "(?-i:AL|AK|AZ|AR|CA|CO|CT|DC|FL|GA|HI|ID|IL|IN|IA|KS|KY|LA|ME|MD|MA"
            + "|MI|MN|MS|MO|NE|NV|NH|NJ|NM|NY|NC|ND|OH|OK|OR|PA|RI|SC|SD|TN|TX|UT|VT|VA|WA|WV|WI|WY)";

    /** "Dublin, Ohio" and "Athens, GA" are not in Europe. */
    private static final Pattern AMERICAN_NAMESAKE = Pattern.compile(
            "\\b(" + ALLOWED_PLACES + "),\\s*(" + US_STATES + "|" + US_STATE_CODES + ")\\b", FLAGS);

    /** Some codes are of a Dutch or Italian province too: "Amsterdam, NH" is in North Holland, not in New Hampshire. */
    private static final Pattern DUTCH = Pattern.compile("\\b(amsterdam|haarlem|hilversum|alkmaar|amstelveen|hoofddorp|zaandam),\\s*(?-i:NH)\\b"
            + "|\\butrecht,\\s*(?-i:UT)\\b|\\b(almere|lelystad),\\s*(?-i:FL)\\b", FLAGS);
    private static final Pattern ITALIAN = Pattern.compile("\\b(milano,\\s*(?-i:MI)|varese,\\s*(?-i:VA)|como,\\s*(?-i:CO)|palermo,\\s*(?-i:PA)|catania,\\s*(?-i:CT)"
            + "|cagliari,\\s*(?-i:CA)|modena,\\s*(?-i:MO)|messina,\\s*(?-i:ME)|mantova,\\s*(?-i:MN)|arezzo,\\s*(?-i:AR)|alessandria,\\s*(?-i:AL))\\b", FLAGS);
    /** Between two places. Not the comma: after it there is where the place is. */
    private static final Pattern MORE_PLACES = Pattern.compile("[;|/\\n]|\\bor\\b", FLAGS);

    private static final Pattern NORTHERN_IRELAND = Pattern.compile("\\bnorthern ireland\\b", FLAGS);

    private static final Pattern ALLOWED = Pattern.compile(
            "\\b(" + countryNames(true) + "|" + ALLOWED_PLACES + ")\\b"
                    + "|[,(]\\s*(?-i:" + String.join("|", AllowedCountries.CODES) + ")\\b", FLAGS);

    private static final Pattern OUTSIDE = Pattern.compile(
            "\\b(" + countryNames(false) + "|" + OUTSIDE_PLACES + "|" + US_STATES + ")(?!\\w)"
                    + "|,\\s*" + US_STATE_CODES + "\\b", FLAGS);

    /** A code of a state that is a word of the sentence, written in capital letters: something else comes after it, but not a post code. */
    private static final Pattern ENGLISH_WORD = Pattern.compile(",\\s*(OR|IN|ME|OK|HI)\\s+(?!\\d{5})(?=\\w)");

    private static final Pattern WORLDWIDE = Pattern.compile("\\b(worldwide|anywhere|global)\\b", FLAGS);

    /** One of the places is just "Remote", with no country. */
    private static final Pattern REMOTE = Pattern.compile(
            "(^|;|\\|)\\s*(fully |100% )?remote\\s*($|;|\\|)", FLAGS);

    private LocationFilter() {
    }

    /**
     * With several places, one allowed place is enough.
     *
     * @param country ISO code sent by the job board, null if it sends none. It is the country of the first place only,
     *                so it decides only when there is one place and the text does not tell where it is.
     */
    public static boolean matches(String location, String country) {
        String text = simplified(location);
        if (ALLOWED.matcher(text).find() || WORLDWIDE.matcher(text).find()) {
            return true;
        }
        if (OUTSIDE.matcher(text).find()) {
            return REMOTE.matcher(text).find() || namesALargeCity(text); // "London; Remote", "Manchester or Kosice"
        }
        return country == null || location.contains(";")
                || AllowedCountries.CODES.contains(country.toUpperCase(Locale.ROOT));
    }

    /** One of the places is a city that is not among the ones above, and that no other country has too. */
    private static boolean namesALargeCity(String text) {
        String[] places = MORE_PLACES.split(text);
        return places.length > 1 && Arrays.stream(places).anyMatch(place -> CityFinder.largeCity(place).isPresent());
    }

    /** Is one of our countries, or one of their towns, in this text? */
    public static boolean namesAllowedPlace(String text) {
        return ALLOWED.matcher(simplified(text)).find();
    }

    /** Does this text tell where the job is, in or out of the allowed countries? "Remote", "Headquarter" or an unknown town do not. */
    public static boolean saysWhere(String place) {
        String text = simplified(place);
        return ALLOWED.matcher(text).find() || WORLDWIDE.matcher(text).find() || OUTSIDE.matcher(text).find();
    }

/** Does this text name a place where a visa is needed? It can be a city or a whole sentence. */
public static boolean namesOutsidePlace(String text) {
    // "Join us" is not the United States, and in "a degree, OR 2+ years" there is no Oregon
    return OUTSIDE.matcher(simplified(ENGLISH_WORD.matcher(text.replaceAll("\\bus\\b", "")).replaceAll(" "))).find();
}

/** False also when the place is only unknown, like a small town. */
public static boolean isSurelyAllowed(String place) {
    return ALLOWED.matcher(simplified(place)).find() && !namesOutsidePlace(place);
}

private static String simplified(String location) {
    String ours = ITALIAN.matcher(DUTCH.matcher(location).replaceAll("Netherlands")).replaceAll("Italy");
    return NORTHERN_IRELAND.matcher(AMERICAN_NAMESAKE.matcher(ours).replaceAll("USA")).replaceAll("UK");
}

/** English names of all the countries in the world, allowed or not. Java already knows them. */
    private static String countryNames(boolean allowed) {
        return Arrays.stream(Locale.getISOCountries())
                .filter(code -> AllowedCountries.CODES.contains(code) == allowed)
                .map(code -> Locale.of("", code).getDisplayCountry(Locale.ENGLISH))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
    }
}
