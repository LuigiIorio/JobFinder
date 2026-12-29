package io.github.luigiiorio.jobfinder.sync;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Cheap check on the title: is this a job where one writes code? Claude is paid to read every posting that passes.
 *
 * <p>What counts is the job, not the team: "Backend Engineer, Sales Tools" is a developer, "Sales Engineer" is not. So it looks at
 * the word that says the job ("engineer", "developer") and then at the ones before it, the nearest first:
 * <ul>
 * <li>"Software Engineer, Security": a developer word, it passes
 * <li>"Data Engineer", "Cloud Engineer": an engineer who writes code, it passes. "Data Architect" does not
 * <li>"Software Support Engineer": the nearest word is of another job, it is left out
 * <li>"Senior Engineer II": nothing says which engineer. It passes, unless the rest of the title does: "Senior Engineer, Mechanical"
 * <li>"Payroll Engineer": a word that we do not know. An engineer can be anything and is left out, a developer passes
 * </ul>
 * The titles in the other languages of our countries are in {@link ForeignDeveloperTitle}.
 */
public final class DeveloperTitleFilter {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final String LANGUAGES = "java|kotlin|scala|python|golang|go(?![- ]to)|rust|ruby|rails|php|laravel|symfony|perl|elixir|erlang|"
            + "haskell|clojure|cobol|swift|objective-c|flutter|dart|typescript|javascript|node\\.?js|node(?=/|\\s*$)|react(\\.?js)?|angular|vue(\\.?js)?|"
            + "next\\.?js|django|spring(?! 20)|drupal|wordpress|c\\+\\+|c#|c/c\\+\\+|\\.net|dotnet";

    /** The words of a developer. */
    private static final String DEVELOPER = "software|sw|back[- ]?end|front[- ]?end|full[- ]?stack|web|mobile|android|ios|"
            + "web3|blockchain|smart contracts?|ui|api|game|gameplay|compilers?|middleware|" + LANGUAGES;

    /** The words of an engineer who writes code too: data, artificial intelligence, and what the software runs on. Not of an architect. */
    private static final String CODE_TOO = "devops|devsecops|secdevops|cloudops|sre|(site|database|cloud|platform|infrastructure|systems?|services?) reliability|"
            + "platforms?|cloud|infra|infrastructure|kubernetes|k8s|linux|aws|azure|gcp|observability|ci|ci/cd|"
            + "developer (experience|productivity|platforms?|tools|tooling)|dev ?ex|devx|"
            + "embedded|algorithms?|distributed systems|microservices|low latency|gpu( clusters?)?|hypervisor|autonomy|salesforce|unity|"
            + "big data|data|databases?|analytics|etl|elt|dataops|"
            + "ai|artificial intelligence|gen ?ai|ai/ml|ml|machine learning|deep learning|reinforcement learning|mlops|llmops|llms?|nlp|computer vision|perception|"
            + "foundation models?|agentic|(pre|post)-?training|"
            + "forward[- ]deployed|(test|qa|quality|quality assurance) automation|automation (test|testing|qa)|(development|engineer) in test|sdet";

    /** Only next to "engineer": "Product Assurance Engineer" and "Engineer, Product Support" are other jobs. */
    private static final Pattern PRODUCT = Pattern.compile("(?<!\\w)product( (growth|software|ai))?\\s*$", FLAGS);

    /** Things that are built, but not with code: "Electrical Product Engineer", "ASIC Front-End Engineer". */
    private static final String HARDWARE = "mechanic(s|al)?|mechatronics?|electr\\w+|hardware|firmware|fpga|asic|rtl|soc|plc|cnc|rf|silicon|"
            + "manufacturing|production|process|industrial|civil|structural|materials?|chemi\\w+|thermal|optic\\w*|voltage|substation|"
            + "transmission|equipment|battery|fire|hvac|construction|propulsion|antenna|recipe|hv|cmm|controls|mems|analog|mixed[- ]signal|layout|semiconductors?|data[- ]?cent(er|re)s?";

    /** The words of other jobs. */
    private static final String OTHER = HARDWARE + "|robot\\w*|network(s|ing)?|telecom\\w*|"
            + "support|customers?|clients?|success|(?<!forward[- ])deployed|deployment|implementation|onboarding|field|services?|"
            + "(pre-?)?sales|solutions?|partners?|business|account|consult(ant|ing)|"
            + "tests?|testing|testers?|qa|quality|validation|verification|"
            + "bi|(?<!machine |deep |reinforcement )learning|research|modell?ing|(?<!site )reliability|"
            + "(cyber ?|info)?sec(urity)?|devrel|content|curriculum|talent|project|real estate|property";

    /** They say nothing about the job. */
    private static final Pattern NEUTRAL = Pattern.compile("(senior|sr|snr|junior|jr|staff|principal|lead|leading|distinguished|associate|experienced|expert|"
            + "graduate|grad|new|intern|internship|trainee|apprentice|working|student|entry|mid|middle|level|founding|founder|"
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
    /** The hardware first: "data center" is not "data". */
    private static final Pattern ANY_WORD = word("(?<hardware>" + HARDWARE + ")|(?<developer>" + DEVELOPER + ")|(?<code>" + CODE_TOO + ")|(?<other>" + OTHER + ")");
    private static final String AND_MORE = ")\\s*(/|&|\\+|\\band\\b|\\bor\\b)\\s*[\\w-]+( learning)?\\s*$";
    /** "Software/Test Engineer", "Backend & Security Engineer": two jobs, and one is enough. */
    private static final Pattern ONE_OF_TWO = Pattern.compile("(?<!\\w)(" + DEVELOPER + AND_MORE, FLAGS);
    /** The same with "Cloud & Network Engineer", but not with "Data & AI Architect" or "Data & Sales Engineer". */
    private static final Pattern CODE_AND_MORE = Pattern.compile("(?<!\\w)(" + CODE_TOO + AND_MORE.replace("[\\w-]+", "(?!(pre-?)?sales|solutions?|support|customers?|field)[\\w-]+"), FLAGS);
    /** "Backend Platform Engineer", "Java Cloud Engineer": where the software runs, and it is still software. */
    private static final Pattern PLACE_OF_THE_SOFTWARE = Pattern.compile(
            "(?<!\\w)(back[- ]?end|full[- ]?stack|" + LANGUAGES + ")\\s+(platforms?|cloud|infra|infrastructure|services?)\\s*$", FLAGS);
    /** "Railway Infrastructure Engineer", "Offshore Platform Engineer", "Cloud Engineer (Presales)": the word is the same, the job is not. */
    private static final Pattern NOT_THAT_CODE = word("civil|rail|railways?|highways?|offshore|drilling|cooling|cabling|water infrastructure|pre-?sales|technical support");
    /** Only next to "developer": a "Solutions Engineer" helps to sell, a "Solution Developer" writes code. */
    private static final Pattern BUILT_BY_DEVELOPERS = Pattern.compile("(?<!\\w)solutions?\\s*$", FLAGS);
    /** "Research Engineer, Foundation Models": who writes the code of the research. "Threat Research Engineer" looks for something else. */
    private static final Pattern RESEARCH = Pattern.compile("(?<!\\w)research\\s*$", FLAGS);
    private static final Pattern OTHER_RESEARCH = word("threat|security|user|market|mechanic(s|al)|materials?|chemi\\w+");

    /**
     * Who leads people or hires them, and does not write the code. Before the first comma: "Backend Engineer, Password Manager" passes,
     * and "(Senior) Manager Data Platform" does not.
     */
    private static final Pattern MANAGER = Pattern.compile("^\\W*(\\([^)]*\\))?[^,(|]*\\b(managers?|mgr|director|head|chief \\w+|cto|"
            + "recruit\\w*|sourcer|talent acquisition|manager:in|\\w*leiter(in|:in|/in|\\*in)?)\\b"
            // In a bank "Full Stack Engineer - Vice President" is a level
            + "|^((?!engineer\\b|developer\\b)[^,(|])*\\b(vp|vice president)\\b", FLAGS);

    /** "C++ Tech Lead", "AI Technical Lead". "SEO Technical Lead" is another job. */
    private static final Pattern TECH_LEAD = Pattern.compile("(?<!\\w)(" + DEVELOPER + "|" + CODE_TOO + ")[ -]+(tech|technical) lead\\b", FLAGS);
    /** "Systems Engineer - Platform / SRE": the word that we do not know becomes clear. */
    private static final Pattern RUNS_THE_SOFTWARE = word("devops|sre|kubernetes");

    /** Titles without "engineer" or "developer". */
    private static final Pattern DEVELOPER_WITHOUT_THE_WORD = Pattern.compile("\\bsoftware|back[- ]?end|front[- ]?end|full[- ]?stack|"
            + "\\b(java|kotlin|python|golang|android|ios|sde|sdet|devops|devsecops|mlops|sre)\\b|site reliability|^\\W*(senior |staff |principal )?(tech|technical) lead\\b", FLAGS);
    private static final String OTHER_PEOPLE = "managers?|specialist|analyst|designer|marketing|sales|executive|representative|counsel|"
            + "licen[sc]\\w+|architecte|asset|procurement|buyer|operator|operations|technician|trainer|teacher|tutor|instructor|expert in|coordinator|"
            + "scientist|writer|editor|evangelist|advocate|scrum|owner|testing|berater\\w*|vertrieb\\w*|consultants?|architects?|admin\\w*";
    private static final Pattern OTHER_WITHOUT_THE_WORD = word(OTHER + "|" + OTHER_PEOPLE);

    /** "Management Consultant - Data Engineering", "Account Executive, Cloud Engineering": engineering is only the subject. */
    private static final Pattern OF_ENGINEERING = word(OTHER_PEOPLE + "|partner|curriculum|assistant|account|success|recruit\\w*|hr|people|lawyer|legal|finance|accountant");

    /** The real titles are shorter. The patterns get slow on a very long text, and it is written by somebody else. */
    private static final int LONGEST = 300;

    private DeveloperTitleFilter() {
    }

    public static boolean matches(String title) {
        String oneLine = title.replaceAll("\\s+", " ");
        return isForADeveloper(oneLine.substring(0, Math.min(oneLine.length(), LONGEST)));
    }

    private static boolean isForADeveloper(String title) {
        if (MANAGER.matcher(title).find()) {
            return false;
        }
        if (TECHNICAL_STAFF.matcher(title).find()) {
            return isGenericOrDeveloper(title);
        }
        if (TECH_LEAD.matcher(title).find()) {
            return true;
        }
        Matcher job = JOB.matcher(title);
        boolean jobFound = false;
        while (job.find()) {
            String before = lastPart(title.substring(0, job.start()));
            boolean onlyTheSubject = "engineering".equalsIgnoreCase(job.group(1)) && !"developer".equals(nearest(before))
                    && (jobFound || OF_ENGINEERING.matcher(title).find()); // "Solutions Architect - Data Engineering": the job is the other one
            jobFound = true;
            if (onlyTheSubject) {
                continue;
            }
            String rest = title.substring(0, job.start()) + ", " + title.substring(job.end());
            if (isDeveloper(before, title.substring(job.end()), rest, job.group(2) != null, job.group(1))) {
                return true;
            }
        }
        if (ForeignDeveloperTitle.matches(title)) {
            return true;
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
        boolean architect = "architect".equalsIgnoreCase(engineer);
        boolean code = "code".equals(nearest) && !architect;
        if (code && NOT_THAT_CODE.matcher(rest).find()) {
            return false;
        }
        if (!hardware && ("developer".equals(nearest) || code || PRODUCT.matcher(before).find() || ONE_OF_TWO.matcher(before).find()
                || CODE_AND_MORE.matcher(before).find() && !architect
                || PLACE_OF_THE_SOFTWARE.matcher(before).find()
                || RESEARCH.matcher(before).find() && !OTHER_RESEARCH.matcher(rest).find()
                || developer && BUILT_BY_DEVELOPERS.matcher(before).find())) {
            return true;
        }
        if (hardware || nearest != null) {
            return false;
        }
        boolean generic = hasOnlyNeutralWords(before);
        if (developer) {
            return !generic || isGenericOrDeveloper(rest);
        }
        if (architect) {
            return false; // an architect of something else
        }
        return generic && !engineer.equalsIgnoreCase("engineering") ? isGenericOrDeveloper(rest) && !NOT_THAT_CODE.matcher(rest).find()
                : (DEVELOPER_WORD.matcher(after).find() || RUNS_THE_SOFTWARE.matcher(after).find()) && !OTHER_WORD.matcher(after).find();
    }

    /** Nothing in the title says that it is another job. */
    private static boolean isGenericOrDeveloper(String title) {
        return DEVELOPER_WORD.matcher(title).find() || !OTHER_WORD.matcher(title).find();
    }

    /** "hardware", "developer", "code", "other", or null if there is no word that we know. */
    private static String nearest(String before) {
        String nearest = null;
        Matcher word = ANY_WORD.matcher(before);
        while (word.find()) {
            nearest = Stream.of("hardware", "developer", "code", "other").filter(group -> word.group(group) != null).findFirst().orElseThrow();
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
