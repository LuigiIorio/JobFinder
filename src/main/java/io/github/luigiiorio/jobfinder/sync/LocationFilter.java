package io.github.luigiiorio.jobfinder.sync;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Cheap check on the location: can an EU citizen work there without a visa?
 * Allowed: the EU, Norway, Iceland, Liechtenstein and Switzerland. Not the UK: since Brexit it needs a visa.
 * A posting is dropped only if its location is clearly outside. When in doubt ("Remote", "EMEA", an unknown
 * town) it passes, because the analysis checks the full text later.
 */
final class LocationFilter {

    private static final int FLAGS =
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final Set<String> ALLOWED_COUNTRIES = Set.of(
            "AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR", "HU", "IE", "IT", "LT",
            "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI", "SK", // the EU
            "NO", "IS", "LI", "CH");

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
            "bangalore", "bengaluru", "hyderabad", "mumbai", "pune", "gurgaon", "gurugram", "delhi", "noida", "chennai",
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

    private static final Pattern NORTHERN_IRELAND = Pattern.compile("\\bnorthern ireland\\b", FLAGS);

    private static final Pattern ALLOWED = Pattern.compile(
            "\\b(" + countryNames(true) + "|" + ALLOWED_PLACES + ")\\b"
                    + "|[,(]\\s*(?-i:" + String.join("|", ALLOWED_COUNTRIES) + ")\\b", FLAGS);

    private static final Pattern OUTSIDE = Pattern.compile(
            "\\b(" + countryNames(false) + "|" + OUTSIDE_PLACES + "|" + US_STATES + ")(?!\\w)"
                    + "|,\\s*" + US_STATE_CODES + "\\b", FLAGS);

    /** One of the places is just "Remote" or "Worldwide", with no country. */
    private static final Pattern REMOTE_ANYWHERE = Pattern.compile(
            "\\b(worldwide|anywhere|global)\\b|(^|;|\\|)\\s*(fully |100% )?remote\\s*($|;|\\|)", FLAGS);

    private LocationFilter() {
    }

    /** With several places, one allowed place is enough. */
    static boolean matches(String location) {
        String text = AMERICAN_NAMESAKE.matcher(location).replaceAll("USA");
        text = NORTHERN_IRELAND.matcher(text).replaceAll("UK");
        return ALLOWED.matcher(text).find()
                || REMOTE_ANYWHERE.matcher(text).find()
                || !OUTSIDE.matcher(text).find();
    }

    /** English names of all the countries in the world, allowed or not. Java already knows them. */
    private static String countryNames(boolean allowed) {
        return Arrays.stream(Locale.getISOCountries())
                .filter(code -> ALLOWED_COUNTRIES.contains(code) == allowed)
                .map(code -> Locale.of("", code).getDisplayCountry(Locale.ENGLISH))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
    }
}
