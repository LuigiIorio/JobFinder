package io.github.luigiiorio.jobfinder.sync;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.sync.NewCompanies.Ad;
import io.github.luigiiorio.jobfinder.sync.NewCompanies.Found;
import org.jsoup.Jsoup;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * Finds the companies to add, with one rule: everyone on our job boards that has at least one ad, of any kind, in the countries
 * of the app, that hires for itself, and that is not in JobFinder yet. Every week on GitHub: .github/workflows/new-companies.yml.
 *
 * <p>The addresses come from SOURCES and from infra/companies.csv, where the choices made by hand are too. It writes in
 * target/find-companies: the companies to add, as a migration, the text of the pull request, and the doubtful ones, which stay out
 * until infra/companies.csv says what to do with them. It lives with the tests, so it never goes online.
 */
public class FindCompanies {

    /** Where the addresses come from: to look in one more place, one more line. */
    static final List<CompanySource> SOURCES = List.of(
            // CC BY 4.0, a snapshot of August 2026
            new PublicList("https://github.com/fyrosofttech/lastroundai-hiring-data",
                    "https://raw.githubusercontent.com/fyrosofttech/lastroundai-hiring-data/HEAD/ats-directory/lastroundai-ats-company-directory-2026-08.csv",
                    cells -> cells.size() < 3 ? null : new PublicList.Row(cells.get(0), cells.get(2), cells.get(1))),
            // CC BY 4.0, updated about every week
            new PublicList("https://github.com/currymatician/eu-ats-company-directory",
                    "https://raw.githubusercontent.com/currymatician/eu-ats-company-directory/main/companies.csv",
                    cells -> cells.size() < 3 ? null : new PublicList.Row(cells.get(1), cells.get(2), cells.get(0))),
            new WebIndex());

    /** Who downloads the ads: a new job board needs its line here too. A company on a job board without one cannot be looked at. */
    static final List<JobBoard> JOB_BOARDS = List.of(new GreenhouseClient(), new LeverClient(), new LeverEuropeClient(), new AshbyClient());

    private static final Path MIGRATIONS = Path.of("collection/src/main/resources/db/migration");
    private static final Path README = Path.of("README.md");
    private static final Path BY_HAND = Path.of("infra/companies.csv");
    private static final Path OUT = Path.of("target/find-companies");

    /** add: it is not in the lists. keep: it looked doubtful, and it is fine. leave_out: never */
    private static final Set<String> DECISIONS = Set.of("add", "keep", "leave_out");

    private static final Pattern INSERTED = Pattern.compile("\\('((?:[^']|'')+)',\\s*'("
            + Stream.of(AtsType.values()).map(Enum::name).collect(Collectors.joining("|")) + ")',\\s*'([^']+)'\\)");
    /** The site shows "Tenable" and not "Tenable, Inc.". */
    private static final Pattern LEGAL_FORM = Pattern.compile("(,? (Inc|LLC|Ltd|GmbH|Corp|Limited|B\\.V|AG|SE|plc|SAS|S\\.r\\.l|Srl)\\.?)+\\s*$", Pattern.CASE_INSENSITIVE);
    /** More often Delaware and Montana than Germany and Malta, when the town is not known. */
    private static final Pattern TWO_LETTERS_IN_DOUBT = Pattern.compile("[,(]\\s*(DE|MT)\\b");

    /** Our towns with an American one of the same name that is big enough to have ads. */
    private static final Pattern ALSO_IN_AMERICA = Pattern.compile("\\b(dublin|athens|rome|paris|berlin|copenhagen|milan|vienna|lisbon|warsaw|geneva|hamburg|"
            + "madrid|valencia|bergen|cork|linz|stockholm|bern|florence|naples|verona|cologne|frankfurt|dresden)\\b", Pattern.CASE_INSENSITIVE);
    /** "ATOMS Careers page" is the title of its page. */
    private static final Pattern PAGE_OF_JOBS = Pattern.compile("(?i)[\\s,|-]+(jobs|careers)( page)?$");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<AtsType, JobBoard> jobBoards = JOB_BOARDS.stream().collect(Collectors.toMap(JobBoard::type, Function.identity()));
    private final FileCache files = new FileCache(OUT.resolve("lists"));
    private final List<String> problems = new ArrayList<>();
    /** The ones that somebody has to look at: a whole list or a whole job board. The weekly job ends in red. */
    private final List<String> stopped = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        new FindCompanies().run();
    }

    record ByHand(CompanyAddress address, String decision, String name, String why) {
    }

    record Board(boolean found, List<Ad> ads) {
    }

    private void run() throws IOException {
        Files.createDirectories(OUT);
        Map<CompanyAddress, String> known = new HashMap<>();
        try (Stream<Path> migrations = Files.list(MIGRATIONS)) {
            for (Path file : migrations.toList()) {
                known.putAll(inserted(Files.readString(file)));
            }
        }
        Map<CompanyAddress, ByHand> byHand = byHand(Files.readAllLines(BY_HAND));
        Map<CompanyAddress, String> candidates = toLookAt(candidates(byHand), known.keySet(), byHand);
        candidates.keySet().stream().collect(Collectors.groupingBy(CompanyAddress::type, TreeMap::new, Collectors.counting()))
                .forEach((type, count) -> say("%s: %d addresses to look at", type, count));
        download(candidates.keySet());
        List<Found> found = new ArrayList<>();
        candidates.forEach((address, name) -> {
            Board board = read(address);
            List<Ad> here = board == null ? List.of() : board.ads().stream().filter(ad -> ad.text() != null).toList();
            if (!here.isEmpty()) {
                found.add(new Found(address, name, here, here.stream().anyMatch(FindCompanies::isSurelyHere)));
            }
        });
        say("%d companies have an ad in our countries", found.size());
        String readme = Files.readString(README);
        if (!NewCompanies.saysHowManyCompanies(readme)) {
            problems.add("The README does not say how many companies there are, or says it in another way: update it by hand");
        }
        NewCompanies companies = NewCompanies.of(withRealNames(found, byHand), known.values(), byHand.keySet(), Stream.concat(stopped.stream(), problems.stream()).toList());
        write(companies);
        FileCache.write(OUT.resolve("README.md"), companies.toAdd().isEmpty() ? readme : NewCompanies.readme(readme, known.size() + companies.toAdd().size()));
        FileCache.write(OUT.resolve("stopped.txt"), String.join("\n", stopped));
    }

    private static void write(NewCompanies companies) throws IOException {
        Path migration = OUT.resolve("migration");
        if (Files.exists(migration)) {
            try (Stream<Path> old = Files.list(migration)) {
                for (Path file : old.toList()) {
                    Files.delete(file);
                }
            }
        }
        if (!companies.toAdd().isEmpty()) {
            LocalDate today = LocalDate.now();
            try (Stream<Path> migrations = Files.list(MIGRATIONS)) {
                FileCache.write(migration.resolve(NewCompanies.migrationName(migrations.map(file -> file.getFileName().toString()), today)),
                        companies.migration(today, SOURCES));
            }
        }
        FileCache.write(OUT.resolve("to-check.tsv"), companies.toCheck());
        FileCache.write(OUT.resolve("title.txt"), companies.title());
        FileCache.write(OUT.resolve("summary.md"), companies.summary());
        say("%s\n%s", companies.title(), companies.summary());
    }

    // ---- Where the addresses come from

    /** The companies that a migration adds: they stay known also when they are switched off. */
    static Map<CompanyAddress, String> inserted(String migration) {
        Map<CompanyAddress, String> inserted = new HashMap<>();
        Matcher company = INSERTED.matcher(migration);
        while (company.find()) {
            inserted.put(CompanyAddress.of(AtsType.valueOf(company.group(2)), company.group(3)), company.group(1).replace("''", "'"));
        }
        return inserted;
    }

    static Map<CompanyAddress, ByHand> byHand(List<String> lines) {
        Map<CompanyAddress, ByHand> byHand = new LinkedHashMap<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith("job_board,")) {
                continue;
            }
            List<String> cells = PublicList.cells(line);
            CompanyAddress address = CompanyAddress.of(AtsType.valueOf(cells.get(0)), cells.get(1));
            if (!DECISIONS.contains(cells.get(2))) {
                throw new IllegalArgumentException("infra/companies.csv: \"" + cells.get(2) + "\" is not one of " + DECISIONS + ": " + line);
            }
            byHand.put(address, new ByHand(address, cells.get(2), cells.size() > 3 ? cells.get(3) : "", cells.size() > 4 ? cells.get(4) : ""));
        }
        return byHand;
    }

    private Map<CompanyAddress, String> candidates(Map<CompanyAddress, ByHand> byHand) {
        Map<CompanyAddress, String> candidates = new LinkedHashMap<>();
        for (CompanySource source : SOURCES) {
            try {
                Map<CompanyAddress, String> companies = source.companies(files);
                say("%s: %d companies", source.name(), companies.size());
                if (companies.isEmpty()) {
                    throw new IllegalStateException("no companies at all, maybe it has changed");
                }
                companies.forEach(candidates::putIfAbsent);
            } catch (RuntimeException e) {
                stopped.add(source.name() + " did not answer: " + NewCompanies.clean("" + e.getMessage()));
            }
            problems.addAll(source.problems());
        }
        byHand.values().stream().filter(choice -> choice.decision().equals("add"))
                .forEach(choice -> candidates.putIfAbsent(choice.address(), choice.name()));
        return candidates;
    }

    /** Not the ones that are already in JobFinder, nor the ones left out by hand. */
    static Map<CompanyAddress, String> toLookAt(Map<CompanyAddress, String> candidates, Set<CompanyAddress> known, Map<CompanyAddress, ByHand> byHand) {
        Map<CompanyAddress, String> toLookAt = new LinkedHashMap<>(candidates);
        toLookAt.keySet().removeIf(address -> !address.isValid() || known.contains(address)
                || byHand.containsKey(address) && byHand.get(address).decision().equals("leave_out"));
        return toLookAt;
    }

    // ---- The ads

    private void download(Set<CompanyAddress> addresses) {
        Map<JobBoard, List<CompanyAddress>> missing = new HashMap<>();
        addresses.stream().filter(address -> !FileCache.isFresh(fileOf(address)))
                .forEach(address -> missing.computeIfAbsent(jobBoards.get(address.type()), type -> new ArrayList<>()).add(address));
        int all = missing.values().stream().mapToInt(List::size).sum();
        AtomicInteger done = new AtomicInteger();
        AtomicInteger notAnswered = new AtomicInteger();
        Map<AtsType, Integer> down = new BoardDownload<>(CompanyAddress::slug, new BoardDownload.Receiver<CompanyAddress>() {

            @Override
            public Predicate<String> textNeeded(CompanyAddress address) {
                return title -> true;
            }

            @Override
            public void downloaded(CompanyAddress address, List<FetchedPosting> postings) {
                save(address, new Board(true, postings.stream().map(FindCompanies::ad).toList()));
                count();
            }

            @Override
            public void failed(CompanyAddress address, RuntimeException error) {
                if (error instanceof HttpClientErrorException.NotFound) {
                    save(address, new Board(false, List.of()));
                } else {
                    // "##[" in the log is a command for GitHub, and the message can have some text of the page
                    say("%s %s: %s", address.type(), address.slug(), NewCompanies.clean("" + error.getMessage()).replace("##[", "[["));
                    notAnswered.incrementAndGet();
                }
                count();
            }

            private void count() {
                if (done.incrementAndGet() % 250 == 0) {
                    say("%d of %d", done.get(), all);
                }
            }
        }).run(missing);
        down.forEach((type, count) -> stopped.add(type + " stopped answering: " + count + " companies were not looked at"));
        if (notAnswered.get() > 0) {
            problems.add("Pages of jobs that could not be read: " + notAnswered.get());
        }
    }

    private static Ad ad(FetchedPosting posting) {
        boolean here = posting.location() == null ? isOneOfOurs(posting.country()) : canBeHere(posting.location(), posting.country());
        return new Ad(posting.title(), posting.location(), posting.country(), posting.url(),
                posting.publishedAt() == null ? null : posting.publishedAt().toString(),
                !here ? null : posting.description() == null ? "" : Jsoup.parse(posting.description()).text());
    }

    private static boolean canBeHere(String location, String country) {
        return LocationFilter.namesAllowedPlace(TWO_LETTERS_IN_DOUBT.matcher(location).replaceAll(""))
                || !location.contains(";") && !LocationFilter.saysWhere(location) && isOneOfOurs(country);
    }

    /**
     * One of its places is ours, and nothing else is written next to it: "Bergen County, New Jersey" is not Norway. And "Dublin" alone
     * can be the one in Ohio: then the text must name one of our countries, or euros.
     */
    static boolean isSurelyHere(Ad ad) {
        if (ad.location() == null || !LocationFilter.saysWhere(ad.location())) {
            return true;
        }
        if (!namesMoreThanATownOfAmerica(ad.location()) && !namesMoreThanATownOfAmerica(ad.text()) && !ad.text().contains("€")) {
            return false;
        }
        return Stream.of(ad.location().split("[;|/•\\n]| or "))
                .map(place -> TWO_LETTERS_IN_DOUBT.matcher(place).replaceAll("")).anyMatch(LocationFilter::isSurelyAllowed);
    }

    private static boolean namesMoreThanATownOfAmerica(String text) {
        return LocationFilter.namesAllowedPlace(ALSO_IN_AMERICA.matcher(text).replaceAll(" "));
    }

    private static boolean isOneOfOurs(String country) {
        return country != null && AllowedCountries.CODES.contains(country.toUpperCase(Locale.ROOT));
    }

    private static Path fileOf(CompanyAddress address) {
        return OUT.resolve("boards").resolve(address.type().name()).resolve(URLEncoder.encode(address.slug(), StandardCharsets.UTF_8) + ".json");
    }

    static Board read(Path file) {
        return JSON.readValue(file.toFile(), Board.class);
    }

    private static Board read(CompanyAddress address) {
        Path file = fileOf(address);
        return Files.exists(file) ? read(file) : null;
    }

    private static void save(CompanyAddress address, Board board) {
        FileCache.write(fileOf(address), JSON.writeValueAsString(board));
    }

    // ---- The real names: the lists often have only the address

    private List<Found> withRealNames(List<Found> found, Map<CompanyAddress, ByHand> byHand) {
        Map<CompanyAddress, String> names = new ConcurrentHashMap<>();
        Path file = OUT.resolve("names.json");
        if (Files.exists(file)) {
            JSON.readTree(file.toFile()).forEachEntry((key, name) -> {
                String[] parts = key.split("/", 2);
                names.put(new CompanyAddress(AtsType.valueOf(parts[0]), parts[1]), name.asString());
            });
        }
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (AtsType type : AtsType.values()) {
                threads.submit(() -> {
                    for (Found company : found) {
                        if (company.address().type() == type && !names.containsKey(company.address())) {
                            String name = realName(company.address());
                            names.put(company.address(), name == null || name.isBlank() ? company.name() : name.strip());
                        }
                    }
                });
            }
        }
        Map<String, String> toKeep = new TreeMap<>();
        names.forEach((address, name) -> toKeep.put(address.type() + "/" + address.slug(), name));
        FileCache.write(file, JSON.writeValueAsString(toKeep));
        return found.stream().map(company -> {
            ByHand choice = byHand.get(company.address());
            String name = choice != null && !choice.name().isBlank() ? choice.name() : LEGAL_FORM.matcher(PAGE_OF_JOBS.matcher(names.get(company.address())).replaceFirst("")).replaceFirst("");
            return new Found(company.address(), name, company.here(), company.surelyHere());
        }).toList();
    }

    /** What the company wrote on its own page. Null if it cannot be read. One request at a time. */
    private String realName(CompanyAddress address) {
        String slug = URLEncoder.encode(address.slug(), StandardCharsets.UTF_8).replace("+", "%20");
        try {
            Thread.sleep(jobBoards.get(address.type()).pause().plusMillis(100));
            return switch (address.type()) {
                case GREENHOUSE -> JSON.readTree(files.get("https://boards-api.greenhouse.io/v1/boards/" + slug)).path("name").asString();
                case ASHBY -> {
                    String page = files.get("https://jobs.ashbyhq.com/" + slug);
                    int start = page.indexOf("\"organization\":{");
                    Matcher name = Pattern.compile("\"name\":(\"(?:[^\"\\\\]|\\\\.)*\")").matcher(page.substring(Math.max(start, 0)));
                    boolean demo = page.contains("\"isDemoOrg\":true");
                    yield start < 0 || !name.find() ? null : JSON.readValue(name.group(1), String.class) + (demo ? " (demo)" : "");
                }
                case LEVER -> title(files.get("https://jobs.lever.co/" + slug));
                case LEVER_EUROPE -> title(files.get("https://jobs.eu.lever.co/" + slug));
                default -> null; // the name of the lists is enough
            };
        } catch (IOException | RuntimeException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static String title(String page) {
        return HtmlUtils.htmlUnescape(Jsoup.parse(page).title()).replaceFirst("(?i)\\s+(jobs|careers)$", "");
    }

    private static void say(String text, Object... values) {
        System.out.println(text.formatted(values));
    }
}
