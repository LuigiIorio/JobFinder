package io.github.luigiiorio.jobfinder.sync;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cheap check on the title: is this a job for a software developer? Claude is paid to read every posting that passes.
 *
 * <p>What counts is the job, not the team: "Backend Engineer, Data Platform" is a developer, "Data Engineer" is not. So it looks at
 * the word that says the job ("engineer", "developer") and then at the ones before it, the nearest first:
 * <ul>
 * <li>"Software Engineer, Security": a developer word, it passes
 * <li>"Software Support Engineer": the nearest word is of another job, it is left out
 * <li>"Senior Engineer II": nothing says which engineer. It passes, unless the rest of the title does: "Senior Engineer, Data"
 * <li>"Payroll Engineer": a word that we do not know. An engineer can be anything and is left out, a developer passes
 * </ul>
 */
public final class DeveloperTitleFilter {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final String LANGUAGES = "java|kotlin|scala|python|golang|go(?![- ]to)|rust|ruby|rails|php|laravel|symfony|perl|elixir|erlang|"
            + "haskell|clojure|cobol|swift|objective-c|flutter|dart|typescript|javascript|node\\.?js|node(?=/|\\s*$)|react(\\.?js)?|angular|vue(\\.?js)?|"
            + "next\\.?js|django|spring(?! 20)|drupal|wordpress|c\\+\\+|c#|c/c\\+\\+|\\.net|dotnet";

    /** The words of a developer. */
    private static final String DEVELOPER = "software|sw|back[- ]?end|front[- ]?end|full[- ]?stack|web|mobile|android|ios|"
            + "web3|blockchain|smart contracts?|ui|api|game|gameplay|compilers?|middleware|" + LANGUAGES;

    /** Only next to "engineer": "Product Assurance Engineer" and "Engineer, Product Support" are other jobs. */
    private static final Pattern PRODUCT = Pattern.compile("(?<!\\w)product( (growth|software|ai))?\\s*$", FLAGS);

    /** Things that are built, but not with code: "Electrical Product Engineer", "ASIC Front-End Engineer". */
    private static final String HARDWARE = "mechanic(s|al)?|mechatronics?|electr\\w+|hardware|firmware|fpga|asic|rtl|soc|plc|cnc|rf|silicon|"
            + "manufacturing|production|process|industrial|civil|structural|materials?|chemi\\w+|thermal|optic\\w*|voltage|substation|"
            + "transmission|equipment|battery|fire|hvac|construction|propulsion|antenna|recipe";

    /** The words of other jobs. */
    private static final String OTHER = HARDWARE + "|robot\\w*|network(s|ing)?|telecom\\w*|"
            + "support|customers?|clients?|success|deployed|deployment|implementation|onboarding|field|services?|"
            + "(pre-?)?sales|solutions?|partners?|business|account|consult(ant|ing)|"
            + "tests?|testing|testers?|qa|quality|sdet|validation|verification|"
            + "data|analytics?|bi|etl|machine learning|learning|ml|mlops|ai/ml|deep learning|computer vision|research|modell?ing|(pre|post)-?training|"
            + "devops|devsecops|sre|reliability|platforms?|cloud|infra|infrastructure|"
            + "(cyber ?|info)?sec(urity)?|devrel|content|curriculum|talent|project|real estate|property";

    /** They say nothing about the job. */
    private static final Pattern NEUTRAL = Pattern.compile("(senior|sr|snr|junior|jr|staff|principal|lead|leading|distinguished|associate|experienced|expert|"
            + "graduate|grad|new|intern|internship|trainee|apprentice|working|student|entry|mid|middle|level|founding|founder|chief|"
            + "fully|remote|hybrid|freelance|contract|contractor|permanent|part|full|time|part-time|full-time|the|a|an|of|and|or|to|"
            + "x?i{1,3}|iv|v|l?\\d+|m|f|w|d|x|mid-level|mid-senior|entry-level|team|technical|talented|passionate|hands-on)", FLAGS);

    /** The word that says the job. "Developer Advocate" and "Developer Experience" are not developers. */
    private static final Pattern JOB = Pattern.compile("\\b(?:(engineer(?:s|ing)?|architect)|(developer|programmer)s?)\\b"
            + "(?![- ](relations|advoca\\w+|experience|marketing|evangelis\\w+|success|community|support|platform|productivity|tool\\w*|education|"
            + "content|program\\w*|ecosystem|enablement|assistant|gtm|educat\\w+|engagement|manager|recruit\\w+))", FLAGS);

    private static final Pattern TECHNICAL_STAFF = Pattern.compile("\\bmembers? of technical staff\\b", FLAGS);

    private static final Pattern DEVELOPER_WORD = word(DEVELOPER);
    private static final Pattern HARDWARE_WORD = word(HARDWARE);
    private static final Pattern OTHER_WORD = word(OTHER);
    private static final Pattern ANY_WORD = word("(?<developer>" + DEVELOPER + ")|(?<other>" + OTHER + ")");
    /** "Software/Data Engineer", "Backend & Data Engineer": two jobs, and one is enough. */
    private static final Pattern ONE_OF_TWO = Pattern.compile("(?<!\\w)(" + DEVELOPER + ")\\s*(/|&|\\+|\\band\\b|\\bor\\b)\\s*[\\w-]+( learning)?\\s*$", FLAGS);
    /** "Backend Platform Engineer", "Java Cloud Engineer": where the software runs, and it is still software. */
    private static final Pattern PLACE_OF_THE_SOFTWARE = Pattern.compile(
            "(?<!\\w)(back[- ]?end|full[- ]?stack|" + LANGUAGES + ")\\s+(platforms?|cloud|infra|infrastructure|services?)\\s*$", FLAGS);
    /** Only next to "developer": a "Cloud Engineer" takes care of the machines, a "Cloud Developer" writes code. */
    private static final Pattern BUILT_BY_DEVELOPERS = Pattern.compile("(?<!\\w)(cloud|platforms?|solutions?)\\s*$", FLAGS);
    /** "Software Engineer in Test", "Software Engineer, QA". */
    private static final Pattern THEN_TEST = Pattern.compile("^\\W*((i+|iv)\\b\\W*)?(in |for )?(tests?|testing|qa|quality|sdet)\\b(?! (infra|platform|tool))", FLAGS);

    /** Who leads people or hires them, and does not write the code. Before the first comma: "Backend Engineer, Password Manager" passes. */
    private static final Pattern MANAGER = Pattern.compile("^[^,(|]*\\b(managers?|mgr|director|head|vp|vice president|chief (?!engineer)\\w+|cto|"
            + "recruit\\w*|sourcer|talent acquisition|manager:in|teamleiter\\w*|leiter\\w*)\\b", FLAGS);

    /** Titles without "engineer" or "developer". */
    private static final Pattern DEVELOPER_WITHOUT_THE_WORD = Pattern.compile("\\bsoftware|back[- ]?end|front[- ]?end|full[- ]?stack|"
            + "\\b(java|kotlin|python|golang|android|ios|sde)\\b|^\\W*(senior |staff |principal )?(tech|technical) lead\\b", FLAGS);
    private static final Pattern OTHER_WITHOUT_THE_WORD = word(OTHER + "|managers?|specialist|analyst|designer|marketing|sales|executive|representative|counsel|"
            + "licen[sc]\\w+|asset|procurement|buyer|operator|operations|technician|trainer|teacher|tutor|instructor|expert in|coordinator|"
            + "scientist|writer|editor|evangelist|advocate|scrum|owner|testing|berater\\w*|vertrieb\\w*|consultants?|architects?|admin\\w*");

    private DeveloperTitleFilter() {
    }

    public static boolean matches(String title) {
        if (MANAGER.matcher(title).find()) {
            return false;
        }
        if (TECHNICAL_STAFF.matcher(title).find()) {
            return isGenericOrDeveloper(title);
        }
        Matcher job = JOB.matcher(title);
        boolean jobFound = false;
        while (job.find()) {
            jobFound = true;
            String rest = title.substring(0, job.start()) + ", " + title.substring(job.end());
            if (isDeveloper(lastPart(title.substring(0, job.start())), title.substring(job.end()), rest, job.group(2) != null, job.group(1))) {
                return true;
            }
        }
        return !jobFound && DEVELOPER_WITHOUT_THE_WORD.matcher(title).find() && !OTHER_WITHOUT_THE_WORD.matcher(title).find();
    }

    /**
     * @param before what is next to the job, on its left
     * @param rest   all the title without the job
     * @param engineer the word of the job, null if it is "developer" or "programmer"
     */
    private static boolean isDeveloper(String before, String after, String rest, boolean developer, String engineer) {
        String nearest = nearest(before);
        boolean hardware = HARDWARE_WORD.matcher(before).find() && !before.toLowerCase(Locale.ROOT).contains("software");
        if (!hardware && ("developer".equals(nearest) || PRODUCT.matcher(before).find() || ONE_OF_TWO.matcher(before).find()
                || PLACE_OF_THE_SOFTWARE.matcher(before).find()
                || developer && BUILT_BY_DEVELOPERS.matcher(before).find())) {
            return !THEN_TEST.matcher(after).find();
        }
        if (hardware || "other".equals(nearest)) {
            return false;
        }
        boolean generic = hasOnlyNeutralWords(before);
        if (developer) {
            return !generic || isGenericOrDeveloper(rest);
        }
        if (!engineer.regionMatches(true, 0, "engineer", 0, 8)) {
            return false; // an architect of something else
        }
        return generic && !engineer.equalsIgnoreCase("engineering") ? isGenericOrDeveloper(rest)
                : DEVELOPER_WORD.matcher(after).find() && !OTHER_WORD.matcher(after).find();
    }

    /** Nothing in the title says that it is another job. */
    private static boolean isGenericOrDeveloper(String title) {
        return DEVELOPER_WORD.matcher(title).find() || !OTHER_WORD.matcher(title).find();
    }

    /** "developer", "other", or null if there is no word that we know. */
    private static String nearest(String before) {
        String nearest = null;
        Matcher word = ANY_WORD.matcher(before);
        while (word.find()) {
            nearest = word.group("developer") != null ? "developer" : "other";
        }
        return nearest;
    }

    private static boolean hasOnlyNeutralWords(String text) {
        for (String word : text.split("[\\s/&+.:;*\\-]+")) {
            if (!word.isBlank() && !NEUTRAL.matcher(word).matches()) {
                return false;
            }
        }
        return true;
    }

    /** What is next to the job: in "Data Platform, Senior Engineer" only "Senior". */
    private static String lastPart(String text) {
        String[] parts = text.replaceAll("\\([^)]*\\)|\\[[^\\]]*]", " ").split("[,(\\[|:)\\]]|\\s[-–—]\\s?|[–—]");
        return parts.length == 0 ? "" : parts[parts.length - 1];
    }

    /** Without \b at the ends: "C++" and ".NET" do not start or end with a letter. */
    private static Pattern word(String words) {
        return Pattern.compile("(?<![\\w])(?:" + words + ")(?![\\w])", FLAGS);
    }
}
