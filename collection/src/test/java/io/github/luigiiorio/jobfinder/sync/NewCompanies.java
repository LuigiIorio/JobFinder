package io.github.luigiiorio.jobfinder.sync;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;

/**
 * What was found, in the three forms in which it is used: the migration that adds the companies, the doubtful ones that a person has
 * to look at, and the text of the pull request with the numbers.
 *
 * @param toAdd    the companies of the migration
 * @param doubtful the ones that stay out until infra/companies.csv says what to do with them
 * @param problems what could not be looked at
 */
record NewCompanies(List<Found> toAdd, List<Doubtful> doubtful, List<String> problems) {

    /** An ad as it is kept on the disk. The text only if the job is in our countries. */
    record Ad(String title, String location, String country, String url, String publishedAt, String text) {

        /** The ads that the sync would keep for its title. Claude has the last word on them. */
        boolean isForADeveloper() {
            return title != null && DeveloperTitleFilter.matches(title) && !NotOneJob.matches(title);
        }
    }

    /**
     * @param here       its ads in our countries, at least one
     * @param surelyHere the place of at least one of them is clear
     */
    record Found(CompanyAddress address, String name, List<Ad> here, boolean surelyHere) {

        long developerAds() {
            return here.stream().filter(Ad::isForADeveloper).count();
        }

        /** The one that says most about the company. */
        private Ad example() {
            return here.stream().filter(Ad::isForADeveloper).findFirst().orElse(here.getFirst());
        }
    }

    record Doubtful(Found company, List<String> doubts) {
    }

    private static final Pattern NAME_IN_DOUBT = Pattern.compile("recruit|staffing|talent|hiring|headhunt|outsourc|outstaff|freelanc"
            + "|multi-brand"
            + "|\\b(test|demo|sandbox|sample|example|dummy|template)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOR_OTHERS = Pattern.compile("\\b(our|the|a|one of our) client('s|s)? (is|are|based|in|,|–|-)|on behalf of (our|a|one of) "
            + "|\\bclient of ours\\b|(for|with|by) (our|one of our) clients?\\b|staff(ing)? augmentation|outstaff|recruit(ment|ing) (agency|firm|partner)"
            + "|staffing (agency|firm|company)|talent marketplace", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSION = Pattern.compile("V(\\d+)__.*\\.sql");
    private static final Pattern SAFE_LINK = Pattern.compile("https://[\\w./?=&%+-]+");
    /** GitHub accepts 65,536 letters in a pull request, and there are two lists. */
    private static final int LONGEST_LIST = 28_000;

    /**
     * @param known    the names of the companies that are already in JobFinder
     * @param decided  the companies about which infra/companies.csv already says what to do
     * @param problems what could not be looked at
     */
    static NewCompanies of(List<Found> found, Collection<String> known, Set<CompanyAddress> decided, List<String> problems) {
        Map<String, List<Found>> sameName = found.stream().collect(Collectors.groupingBy(company -> simple(company.name())));
        Map<String, String> knownNames = new HashMap<>();
        known.forEach(name -> knownNames.put(simple(name), name));
        List<Found> toAdd = new ArrayList<>();
        List<Doubtful> doubtful = new ArrayList<>();
        for (Found company : found) {
            List<String> doubts = decided.contains(company.address()) ? List.of()
                    : doubts(company, sameName.get(simple(company.name())), knownNames);
            if (doubts.isEmpty()) {
                toAdd.add(company);
            } else {
                doubtful.add(new Doubtful(company, doubts));
            }
        }
        toAdd.sort(Comparator.comparing(company -> simple(company.name())));
        doubtful.sort(Comparator.comparing((Doubtful doubt) -> -doubt.company().developerAds()).thenComparing(doubt -> doubt.company().address().slug()));
        return new NewCompanies(toAdd, doubtful, problems);
    }

    private static List<String> doubts(Found company, List<Found> sameName, Map<String, String> knownNames) {
        List<String> doubts = new ArrayList<>();
        if (!company.surelyHere()) {
            doubts.add("place not sure");
        }
        if (NAME_IN_DOUBT.matcher(company.name() + " " + company.address().slug()).find() || company.name().endsWith("(demo)")) {
            doubts.add("name of an agency or of a test");
        }
        long forOthers = company.here().stream().filter(ad -> FOR_OTHERS.matcher(ad.text()).find()).count();
        if (forOthers * 3 >= company.here().size() && forOthers > 0) {
            doubts.add("it may hire for others (" + forOthers + " ads)");
        }
        if (knownNames.containsKey(simple(company.name()))) {
            doubts.add("same name as " + knownNames.get(simple(company.name())) + ", already here");
        } else {
            String name = company.name().toLowerCase(Locale.ROOT);
            knownNames.values().stream().filter(known -> known.length() > 3 && name.startsWith(known.toLowerCase(Locale.ROOT) + " ")).findFirst()
                    .ifPresent(known -> doubts.add("maybe another page of " + known + ", already here"));
        }
        for (Found other : sameName) {
            if (!other.address().equals(company.address())) {
                doubts.add("same name as " + other.address().type() + " " + other.address().slug());
            }
        }
        return doubts;
    }

    /** "Trade Republic Bank GmbH" and "traderepublicbank" are the same name. */
    private static String simple(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("\\b(gmbh|ag|inc|ltd|limited|llc|se|bv|b\\.v\\.|sas|ab|corp|corporation)\\b\\.?", "")
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    // ---- The migration

    /** The next free number: "V6__add_companies_found_on_2027_01_04.sql". */
    static String migrationName(Stream<String> migrations, LocalDate today) {
        int last = migrations.map(VERSION::matcher).filter(Matcher::matches).mapToInt(version -> Integer.parseInt(version.group(1))).max().orElse(0);
        return "V%d__add_companies_found_on_%s.sql".formatted(last + 1, today.toString().replace('-', '_'));
    }

    String migration(LocalDate today, List<CompanySource> sources) {
        return "-- Companies with at least one ad in our countries on " + today + ", found by FindCompanies.\n-- Addresses from "
                + sources.stream().map(CompanySource::name).collect(Collectors.joining(", ")) + ".\n"
                + "INSERT INTO company (name, ats_type, board_slug) VALUES\n"
                + toAdd.stream().map(company -> "    ('%s', '%s', '%s')".formatted(quoted(clean(company.name())), company.address().type(),
                        quoted(company.address().slug()))).collect(Collectors.joining(",\n")) + ";\n";
    }

    private static String quoted(String text) {
        return text.replace("'", "''");
    }

    /** One line, and nothing that Flyway takes for one of its own variables. The names are written by the companies. */
    static String clean(String name) {
        String clean = name.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}]+", " ").replace("${", "$ {").strip();
        int length = Math.min(100, clean.length());
        return clean.substring(0, clean.offsetByCodePoints(0, clean.codePointCount(0, length))).strip();
    }

    // ---- The README

    private static final Pattern NUMBER_OF_COMPANIES = Pattern.compile("[\\d,]+(?=\\+(\\*\\*)? companies)");

    /** "2,000+ companies" becomes "2,300+ companies", everywhere in the README. Rounded down, because some companies leave. */
    static String readme(String readme, int companies) {
        return NUMBER_OF_COMPANIES.matcher(readme).replaceAll(number(companies / 100 * 100));
    }

    static boolean saysHowManyCompanies(String readme) {
        return NUMBER_OF_COMPANIES.matcher(readme).find();
    }

    // ---- The pull request

    long developerAds() {
        return sum(toAdd, Found::developerAds);
    }

    private long ads() {
        return sum(toAdd, company -> company.here().size());
    }

    private static long sum(List<Found> companies, ToLongFunction<Found> number) {
        return companies.stream().mapToLong(number).sum();
    }

    String title() {
        if (toAdd.isEmpty()) {
            return "Keep the choices made by hand about the companies";
        }
        return "Add %s, with %s for a developer".formatted(count(toAdd.size(), "new company", "new companies"), count(developerAds(), "ad", "ads"));
    }

    private static String count(long number, String one, String many) {
        return number == 1 ? "1 " + one : number(number) + " " + many;
    }

    /** "2,300" also on a computer in Italian. */
    private static String number(long number) {
        return String.format(Locale.US, "%,d", number);
    }

    /** The companies and their ads are written by others: here everything they write is only text (see text()). */
    String summary() {
        StringBuilder summary = new StringBuilder("**%s in our countries today have %s for a developer, and %s of any kind.**\n\n"
                .formatted(count(toAdd.size(), "new company that hires", "new companies that hire"), count(developerAds(), "ad", "ads"), number(ads())));
        summary.append("| Job board | New companies | With a developer job | Ads for a developer | All their ads here |\n|---|---|---|---|---|\n");
        toAdd.stream().collect(Collectors.groupingBy(company -> company.address().type(), TreeMap::new, Collectors.toList()))
                .forEach((type, companies) -> summary.append(row(type, companies)));
        summary.append("\nOnce it is merged, the next download takes their jobs (07:00 and 19:00, Berlin). The jobs show up when Claude has read them.\n");
        if (!problems.isEmpty()) {
            summary.append("\n### Not looked at\n\nThe next run tries again.\n\n");
            problems.stream().limit(20).forEach(problem -> summary.append("- ").append(text(problem)).append('\n'));
        }
        if (!doubtful.isEmpty()) {
            summary.append("\n### To decide: ").append(count(doubtful.size(), "doubtful company", "doubtful companies")).append("\n\n")
                    .append("They are **not** in this pull request. Write a line in `infra/companies.csv`, with `keep` or `leave_out`, and nobody asks again. ")
                    .append("The next run adds the ones to keep.\n\n<details><summary>Show them</summary>\n\n")
                    .append("| Address for the file | Name | Why | Ads for a developer | Example |\n|---|---|---|---|---|\n");
            summary.append(rows(doubtful.stream().map(doubt -> "| %s | %s | %s | %d | %s |\n".formatted(text(address(doubt.company())),
                    text(doubt.company().name()), text(String.join(", ", doubt.doubts())), doubt.company().developerAds(), link(doubt.company().example()))).toList()));
            summary.append("\n</details>\n");
        }
        if (!toAdd.isEmpty()) {
            summary.append("\n### The new companies\n\nThe ones with the most ads for a developer first.\n\n<details><summary>Show them</summary>\n\n")
                    .append("| Company | Job board | Ads for a developer | Example |\n|---|---|---|---|\n");
            summary.append(rows(toAdd.stream().sorted(Comparator.comparingLong(Found::developerAds).reversed())
                    .map(company -> "| %s | %s | %d | %s |\n".formatted(text(company.name()), company.address().type(), company.developerAds(),
                            link(company.example()))).toList()));
            summary.append("\n</details>\n");
        }
        return summary.toString();
    }

    private static String row(AtsType type, List<Found> companies) {
        return "| %s | %s | %s | %s | %s |\n".formatted(type, number(companies.size()), number(companies.stream().filter(company -> company.developerAds() > 0).count()),
                number(sum(companies, Found::developerAds)), number(sum(companies, company -> company.here().size())));
    }

    /** As many as fit, and then how many are left. */
    private static String rows(List<String> rows) {
        StringBuilder fitting = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            if (fitting.length() + rows.get(i).length() > LONGEST_LIST) {
                return fitting.append("\nAnd " + number(rows.size() - i) + " more.\n").toString();
            }
            fitting.append(rows.get(i));
        }
        return fitting.toString();
    }

    private static String address(Found company) {
        return company.address().type() + "," + company.address().slug();
    }

    private static String link(Ad ad) {
        String title = ad.title() == null ? "ad" : ad.title();
        String place = ad.location() == null ? "" : ", " + ad.location();
        String text = text(title + place);
        return ad.url() != null && SAFE_LINK.matcher(ad.url()).matches() ? "[" + text + "](" + ad.url() + ")" : text;
    }

    /**
     * No formatting, no HTML, and nothing that GitHub makes a link of: nobody gets a notification because of an "@" in a title, and
     * "fixes GH-1" closes nothing. An invisible space breaks them.
     */
    static String text(String written) {
        String clean = clean(written).replaceAll("(?i)(@|#|://|www\\.|GH-)", "$1\u200B");
        return clean.replace("&", "&amp;").replace("<", "&lt;").replaceAll("([\\\\`*_{}\\[\\]()#|~!>])", "\\\\$1");
    }

    // ---- For who works on the list on the PC

    String toCheck() {
        return Stream.concat(Stream.of("job_board\tslug\tname\twhy\tads here\tdeveloper ads here\texample\tpage"), doubtful.stream().map(doubt -> {
            Found company = doubt.company();
            Ad example = company.example();
            return String.join("\t", company.address().type().name(), company.address().slug(), company.name(), String.join(" + ", doubt.doubts()),
                    "" + company.here().size(), "" + company.developerAds(),
                    ("" + example.title()).replace('\t', ' ') + " [" + example.location() + "]", "" + example.url());
        })).collect(Collectors.joining("\n"));
    }
}
