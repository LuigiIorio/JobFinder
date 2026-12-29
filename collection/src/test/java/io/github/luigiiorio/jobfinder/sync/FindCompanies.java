package io.github.luigiiorio.jobfinder.sync;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import org.jsoup.Jsoup;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Finds the companies to add, with one rule: everyone on our job boards that has at least one ad, of any kind, in the countries
 * of the app, that hires for itself, and that is not in JobFinder yet. Once a month: infra/find-companies.ps1.
 *
 * <p>The addresses come from two public lists, from the public index of the web (Common Crawl) and from infra/companies.csv, where
 * the choices made by hand are too. It writes in target/find-companies: the companies to add, as a migration, and the doubtful
 * ones, which stay out until infra/companies.csv says what to do with them. It lives with the tests, so it never goes online.
 */
public class FindCompanies {

    /** https://github.com/currymatician/eu-ats-company-directory, CC BY 4.0 */
    private static final String FIRST_LIST =
            "https://raw.githubusercontent.com/currymatician/eu-ats-company-directory/main/companies.csv";
    /** https://datahub.io/lastroundai-hiring-data/lastroundai-hiring-data/ats-directory, CC BY 4.0 */
    private static final String SECOND_LIST = "https://datahub.io/lastroundai-hiring-data/lastroundai-hiring-data/_r/-/ats-directory/"
            + "lastroundai-ats-company-directory-2026-08.csv";
    private static final String WEB_INDEX = "https://index.commoncrawl.org/";

    /** The pages where the companies of each job board are. The European Greenhouse is only another page: the ads are at the same address. */
    private static final Map<String, AtsType> PAGES = Map.of("job-boards.eu.greenhouse.io", AtsType.GREENHOUSE,
            "boards.eu.greenhouse.io", AtsType.GREENHOUSE, "jobs.ashbyhq.com", AtsType.ASHBY, "jobs.eu.lever.co", AtsType.LEVER_EUROPE);
    private static final Set<String> NOT_COMPANIES = Set.of("robots.txt", "embed", "favicon.ico", "sitemap.xml", "assets", "users", "api", "_next");

    private static final Path MIGRATIONS = Path.of("collection/src/main/resources/db/migration");
    private static final Path BY_HAND = Path.of("infra/companies.csv");
    private static final Path OUT = Path.of("target/find-companies");
    /** What was downloaded less than this long ago is not asked again: the command can stop and go on. */
    private static final Duration FRESH = Duration.ofDays(3);

    private static final Pattern INSERTED = Pattern.compile("\\('((?:[^']|'')+)',\\s*'("
            + Stream.of(AtsType.values()).map(Enum::name).collect(Collectors.joining("|")) + ")',\\s*'([^']+)'\\)");
    /** The site shows "Tenable" and not "Tenable, Inc.". */
    private static final Pattern LEGAL_FORM = Pattern.compile("(,? (Inc|LLC|Ltd|GmbH|Corp|Limited|B\\.V|AG|SE|plc|SAS|S\\.r\\.l|Srl)\\.?)+\\s*$", Pattern.CASE_INSENSITIVE);
    /** More often Delaware and Montana than Germany and Malta, when the town is not known. */
    private static final Pattern TWO_LETTERS_IN_DOUBT = Pattern.compile("[,(]\\s*(DE|MT)\\b");
    private static final Pattern NAME_IN_DOUBT = Pattern.compile("recruit|staffing|talent|hiring|headhunt|outsourc|outstaff|freelanc"
            + "|\\b(test|demo|sandbox|sample|example|dummy|template)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOR_OTHERS = Pattern.compile("\\b(our|the|a|one of our) client('s|s)? (is|are|based|in|,|–|-)|on behalf of (our|a|one of) "
            + "|\\bclient of ours\\b|(for|with|by) (our|one of our) clients?\\b|staff(ing)? augmentation|outstaff|recruit(ment|ing) (agency|firm|partner)"
            + "|staffing (agency|firm|company)|talent marketplace", Pattern.CASE_INSENSITIVE);

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20)).build();
    private final Map<AtsType, JobBoard> jobBoards = new EnumMap<>(AtsType.class);

    public static void main(String[] args) throws IOException {
        new FindCompanies().run();
    }

    private FindCompanies() {
        for (JobBoard jobBoard : List.of(new GreenhouseClient(), new LeverClient(), new LeverEuropeClient(), new AshbyClient(), new TeamtailorClient())) {
            jobBoards.put(jobBoard.type(), jobBoard);
        }
    }

    /** A company on a job board. Capital letters make no difference in the addresses. */
    private record Key(AtsType type, String slug) {

        static Key of(AtsType type, String slug) {
            return new Key(type, slug.toLowerCase(Locale.ROOT));
        }
    }

    /** @param decision add: it is not in the lists. keep: it looked doubtful, and it is fine. leave_out: never */
    private record ByHand(Key key, String decision, String name, String why) {
    }

    /** An ad as it is kept on the disk. The text only if the job is in our countries. */
    record Ad(String title, String location, String country, String url, String publishedAt, String text) {
    }

    record Board(boolean found, List<Ad> ads) {
    }

    private record Found(Key key, String name, List<Ad> here, boolean surelyHere) {
    }

    private void run() throws IOException {
        Files.createDirectories(OUT);
        Map<Key, String> known = known();
        Map<Key, ByHand> byHand = byHand();
        CompletableFuture<Set<Key>> webIndex = CompletableFuture.supplyAsync(this::fromTheWebIndex); // slow: in the meantime the lists
        Map<Key, String> candidates = candidates();
        byHand.values().stream().filter(choice -> choice.decision().equals("add"))
                .forEach(choice -> candidates.putIfAbsent(choice.key(), choice.name()));
        removeKnown(candidates, known, byHand);
        download(candidates.keySet());
        webIndex.join().forEach(key -> candidates.putIfAbsent(key, key.slug()));
        removeKnown(candidates, known, byHand);
        download(candidates.keySet());
        List<Found> found = new ArrayList<>();
        candidates.forEach((key, name) -> {
            Board board = read(key);
            List<Ad> here = board == null ? List.of() : board.ads().stream().filter(ad -> ad.text() != null).toList();
            if (!here.isEmpty()) {
                found.add(new Found(key, name, here, here.stream().anyMatch(FindCompanies::isSurelyHere)));
            }
        });
        say("%d companies have an ad in our countries", found.size());
        write(withRealNames(found, byHand), known, byHand);
    }

    private static void removeKnown(Map<Key, String> candidates, Map<Key, String> known, Map<Key, ByHand> byHand) {
        candidates.keySet().removeAll(known.keySet());
        candidates.keySet().removeIf(key -> byHand.containsKey(key) && byHand.get(key).decision().equals("leave_out"));
        candidates.keySet().stream().collect(Collectors.groupingBy(Key::type, TreeMap::new, Collectors.counting()))
                .forEach((type, count) -> say("%s: %d addresses to look at", type, count));
    }

    // ---- Where the addresses come from

    /** The companies that are already in JobFinder, also the ones that were switched off. */
    private static Map<Key, String> known() throws IOException {
        Map<Key, String> known = new HashMap<>();
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            for (Path file : files.toList()) {
                Matcher company = INSERTED.matcher(Files.readString(file));
                while (company.find()) {
                    known.put(Key.of(AtsType.valueOf(company.group(2)), company.group(3)), company.group(1).replace("''", "'"));
                }
            }
        }
        return known;
    }

    private static Map<Key, ByHand> byHand() throws IOException {
        Map<Key, ByHand> byHand = new LinkedHashMap<>();
        for (String line : Files.readAllLines(BY_HAND)) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith("job_board,")) {
                continue;
            }
            List<String> cells = cells(line);
            Key key = Key.of(AtsType.valueOf(cells.get(0)), cells.get(1));
            byHand.put(key, new ByHand(key, cells.get(2), cells.size() > 3 ? cells.get(3) : "", cells.size() > 4 ? cells.get(4) : ""));
        }
        return byHand;
    }

    private Map<Key, String> candidates() {
        Map<Key, String> candidates = new LinkedHashMap<>();
        for (String line : lines(SECOND_LIST, "second-list.csv")) {
            List<String> cells = cells(line);
            jobBoardNamed(cells.get(0)).ifPresent(type -> candidates.putIfAbsent(Key.of(type, cells.get(2)), cells.get(1)));
        }
        for (String line : lines(FIRST_LIST, "first-list.csv")) {
            List<String> cells = cells(line);
            String address = cells.size() < 3 ? "" : cells.get(2);
            // On Teamtailor every company has its own site: the name is the host
            String slug = cells.size() > 1 && cells.get(1).equals("teamtailor") ? address.replaceFirst("^https?://", "").replaceFirst("/.*", "")
                    : firstStep(pathOf(address));
            if (!slug.isEmpty()) {
                boolean european = address.startsWith("https://jobs.eu.lever.co/");
                jobBoardNamed(cells.get(1)).ifPresent(type ->
                        candidates.putIfAbsent(Key.of(european ? AtsType.LEVER_EUROPE : type, slug), cells.get(0)));
            }
        }
        return candidates;
    }

    private static Optional<AtsType> jobBoardNamed(String name) {
        return Stream.of(AtsType.values()).filter(type -> type.name().equalsIgnoreCase(name)).findFirst();
    }

    /** The last three crawls of the web. It is slow and often busy: what it does not answer is said, and the rest goes on. */
    private Set<Key> fromTheWebIndex() {
        Set<Key> keys = new HashSet<>();
        List<String> crawls = new ArrayList<>();
        JSON.readTree(String.join("", lines(WEB_INDEX + "collinfo.json", "web-index.json"))).forEach(crawl -> crawls.add(crawl.get("id").asString()));
        for (String crawl : crawls.subList(0, Math.min(3, crawls.size()))) {
            for (var page : PAGES.entrySet()) {
                String query = WEB_INDEX + crawl + "-index?url=" + page.getKey() + "/*&output=json";
                try {
                    int parts = JSON.readTree(String.join("", lines(query + "&showNumPages=true", crawl + "-" + page.getKey() + "-parts.json")))
                            .path("pages").asInt();
                    for (int part = 0; part < parts; part++) {
                        addPart(keys, page.getValue(), query + "&fl=url&page=" + part, crawl + "-" + page.getKey() + "-" + part + ".json");
                    }
                } catch (RuntimeException e) {
                    say("The web index does not answer about %s in %s (%s). Run the command again for the rest", page.getKey(), crawl, e.getMessage());
                }
            }
        }
        return keys;
    }

    private void addPart(Set<Key> keys, AtsType type, String query, String fileName) {
        try {
            for (String line : lines(query, fileName)) {
                String slug = firstStep(pathOf(JSON.readTree(line).path("url").asString()));
                if (slug.matches("[\\w.%+ -]{2,60}") && !NOT_COMPANIES.contains(slug)) {
                    keys.add(Key.of(type, slug));
                }
            }
        } catch (RuntimeException e) {
            forget(fileName); // it can be there and be cut in the middle
            say("The web index does not answer: %s is missing (%s). Run the command again for the rest", fileName, e.getMessage());
        }
    }

    private static String pathOf(String address) {
        String withoutHost = address.replaceFirst("https?://[^/]+", "");
        return withoutHost.replaceFirst("[?#].*", "");
    }

    /** "/acme/123" is the company acme. */
    private static String firstStep(String path) {
        String[] steps = path.split("/");
        return steps.length < 2 ? "" : URLDecoder.decode(steps[1].replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    // ---- The ads

    private void download(Set<Key> keys) {
        Map<JobBoard, List<Key>> missing = new HashMap<>();
        keys.stream().filter(key -> !isFresh(fileOf(key)))
                .forEach(key -> missing.computeIfAbsent(jobBoards.get(key.type()), type -> new ArrayList<>()).add(key));
        int all = missing.values().stream().mapToInt(List::size).sum();
        AtomicInteger done = new AtomicInteger();
        Map<AtsType, Integer> down = new BoardDownload<>(Key::slug, new BoardDownload.Receiver<Key>() {

            @Override
            public Predicate<String> textNeeded(Key key) {
                return title -> true;
            }

            @Override
            public void downloaded(Key key, List<FetchedPosting> postings) {
                save(key, new Board(true, postings.stream().map(FindCompanies::ad).toList()));
                count();
            }

            @Override
            public void failed(Key key, RuntimeException error) {
                if (error instanceof HttpClientErrorException.NotFound) {
                    save(key, new Board(false, List.of()));
                } else {
                    say("%s %s: %s", key.type(), key.slug(), error.getMessage());
                }
                count();
            }

            private void count() {
                if (done.incrementAndGet() % 250 == 0) {
                    say("%d of %d", done.get(), all);
                }
            }
        }).run(missing);
        down.forEach((type, count) -> say("%s stopped answering: %d companies were not looked at. Run the command again later", type, count));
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

    /** One of its places is ours, and nothing else is written next to it: "Bergen County, New Jersey" is not Norway. */
    private static boolean isSurelyHere(Ad ad) {
        return ad.location() == null || !LocationFilter.saysWhere(ad.location()) || Stream.of(ad.location().split("[;|/•\\n]| or "))
                .map(place -> TWO_LETTERS_IN_DOUBT.matcher(place).replaceAll("")).anyMatch(LocationFilter::isSurelyAllowed);
    }

    private static boolean isOneOfOurs(String country) {
        return country != null && AllowedCountries.CODES.contains(country.toUpperCase(Locale.ROOT));
    }

    private static Path fileOf(Key key) {
        return OUT.resolve("boards").resolve(key.type().name()).resolve(URLEncoder.encode(key.slug(), StandardCharsets.UTF_8) + ".json");
    }

    static Board read(Path file) {
        return JSON.readValue(file.toFile(), Board.class);
    }

    private static Board read(Key key) {
        Path file = fileOf(key);
        return Files.exists(file) ? read(file) : null;
    }

    private static void save(Key key, Board board) {
        write(fileOf(key), JSON.writeValueAsString(board));
    }

    // ---- The real names: the lists often have only the address

    private List<Found> withRealNames(List<Found> found, Map<Key, ByHand> byHand) {
        Map<Key, String> names = new HashMap<>();
        Path file = OUT.resolve("names.json");
        if (Files.exists(file)) {
            JSON.readTree(file.toFile()).forEachEntry((key, name) -> {
                String[] parts = key.split("/", 2);
                names.put(new Key(AtsType.valueOf(parts[0]), parts[1]), name.asString());
            });
        }
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (AtsType type : AtsType.values()) {
                threads.submit(() -> {
                    for (Found company : found) {
                        if (company.key().type() == type && !names.containsKey(company.key())) {
                            String name = realName(company.key());
                            synchronized (names) {
                                names.put(company.key(), name == null || name.isBlank() ? company.name() : name.strip());
                            }
                        }
                    }
                });
            }
        }
        Map<String, String> toKeep = new TreeMap<>();
        names.forEach((key, name) -> toKeep.put(key.type() + "/" + key.slug(), name));
        write(file, JSON.writeValueAsString(toKeep));
        return found.stream().map(company -> {
            ByHand choice = byHand.get(company.key());
            String name = choice != null && !choice.name().isBlank() ? choice.name() : LEGAL_FORM.matcher(names.get(company.key())).replaceFirst("");
            return new Found(company.key(), name, company.here(), company.surelyHere());
        }).toList();
    }

    /** What the company wrote on its own page. Null if it cannot be read. One request at a time. */
    private String realName(Key key) {
        String slug = URLEncoder.encode(key.slug(), StandardCharsets.UTF_8).replace("+", "%20");
        try {
            Thread.sleep(jobBoards.get(key.type()).pause().plusMillis(100));
            return switch (key.type()) {
                case GREENHOUSE -> JSON.readTree(get("https://boards-api.greenhouse.io/v1/boards/" + slug)).path("name").asString();
                case ASHBY -> {
                    String page = get("https://jobs.ashbyhq.com/" + slug);
                    int start = page.indexOf("\"organization\":{");
                    Matcher name = Pattern.compile("\"name\":(\"(?:[^\"\\\\]|\\\\.)*\")").matcher(page.substring(Math.max(start, 0)));
                    boolean demo = page.contains("\"isDemoOrg\":true");
                    yield start < 0 || !name.find() ? null : JSON.readValue(name.group(1), String.class) + (demo ? " (demo)" : "");
                }
                case LEVER -> title(get("https://jobs.lever.co/" + slug));
                case LEVER_EUROPE -> title(get("https://jobs.eu.lever.co/" + slug));
                case TEAMTAILOR -> null; // the name in the lists is enough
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

    // ---- What comes out

    private static void write(List<Found> found, Map<Key, String> known, Map<Key, ByHand> byHand) {
        Map<String, List<Found>> sameName = found.stream().collect(Collectors.groupingBy(company -> simple(company.name())));
        Map<String, String> knownNames = new HashMap<>();
        known.values().forEach(name -> knownNames.put(simple(name), name));

        List<Found> toAdd = new ArrayList<>();
        List<String> toCheck = new ArrayList<>();
        toCheck.add("job_board\tslug\tname\twhy\tads here\tdeveloper ads here\texample\tpage");
        for (Found company : found) {
            List<String> doubts = new ArrayList<>();
            if (!byHand.containsKey(company.key())) {
                doubts = doubts(company, sameName.get(simple(company.name())), knownNames);
            }
            if (doubts.isEmpty()) {
                toAdd.add(company);
            } else {
                Ad example = developerAds(company).findFirst().orElse(company.here().getFirst());
                toCheck.add(String.join("\t", company.key().type().name(), company.key().slug(), company.name(), String.join(" + ", doubts),
                        "" + company.here().size(), "" + developerAds(company).count(),
                        example.title().replace('\t', ' ') + " [" + example.location() + "]", "" + example.url()));
            }
        }
        write(OUT.resolve("to-check.tsv"), String.join("\n", toCheck));
        toAdd.sort(Comparator.comparing(company -> simple(company.name())));
        write(OUT.resolve("new-companies.sql"), "-- Companies with at least one ad in our countries on " + LocalDate.now()
                + ", found by infra/find-companies.ps1.\n-- Addresses from https://github.com/currymatician/eu-ats-company-directory and"
                + " https://datahub.io/lastroundai-hiring-data (CC BY 4.0), and from Common Crawl.\n"
                + "INSERT INTO company (name, ats_type, board_slug) VALUES\n"
                + toAdd.stream().map(company -> "    ('%s', '%s', '%s')".formatted(company.name().replace("'", "''"), company.key().type(),
                        company.key().slug().replace("'", "''"))).collect(Collectors.joining(",\n")) + ";\n");
        toAdd.stream().collect(Collectors.groupingBy(company -> company.key().type(), TreeMap::new, Collectors.counting()))
                .forEach((type, count) -> say("%s: %d new companies", type, count));
        say("%d to add: %s", toAdd.size(), OUT.resolve("new-companies.sql"));
        say("%d to check by hand: %s", toCheck.size() - 1, OUT.resolve("to-check.tsv"));
    }

    private static List<String> doubts(Found company, List<Found> sameName, Map<String, String> knownNames) {
        List<String> doubts = new ArrayList<>();
        if (!company.surelyHere()) {
            doubts.add("place not sure");
        }
        if (NAME_IN_DOUBT.matcher(company.name() + " " + company.key().slug()).find() || company.name().endsWith("(demo)")) {
            doubts.add("name of an agency or of a test");
        }
        long forOthers = company.here().stream().filter(ad -> FOR_OTHERS.matcher(ad.text()).find()).count();
        if (forOthers * 3 >= company.here().size() && forOthers > 0) {
            doubts.add("it may hire for others (" + forOthers + " ads)");
        }
        if (knownNames.containsKey(simple(company.name()))) {
            doubts.add("same name as " + knownNames.get(simple(company.name())) + ", already here");
        }
        for (Found other : sameName) {
            if (!other.key().equals(company.key())) {
                doubts.add("same name as " + other.key().type() + " " + other.key().slug());
            }
        }
        return doubts;
    }

    private static Stream<Ad> developerAds(Found company) {
        return company.here().stream().filter(ad -> ad.title() != null && DeveloperTitleFilter.matches(ad.title()));
    }

    /** "Trade Republic Bank GmbH" and "traderepublicbank" are the same name. */
    private static String simple(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("\\b(gmbh|ag|inc|ltd|limited|llc|se|bv|b\\.v\\.|sas|ab|corp|corporation)\\b\\.?", "")
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    // ---- Small things

    /** Downloaded once, then from the disk. */
    private List<String> lines(String address, String fileName) {
        Path file = OUT.resolve("lists").resolve(fileName);
        if (!isFresh(file)) {
            write(file, getPatiently(address));
        }
        try {
            return Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void forget(String fileName) {
        try {
            Files.deleteIfExists(OUT.resolve("lists").resolve(fileName));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String getPatiently(String address) {
        for (int attempt = 1; ; attempt++) {
            try {
                return get(address);
            } catch (IOException e) {
                if (attempt == 4) {
                    throw new UncheckedIOException(e);
                }
                sleep(Duration.ofSeconds(5L * attempt));
            }
        }
    }

    private String get(String address) throws IOException {
        try {
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(90)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("status " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static boolean isFresh(Path file) {
        try {
            return Files.exists(file) && Files.getLastModifiedTime(file).toInstant().isAfter(Instant.now().minus(FRESH));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One line of a CSV file: a value with a comma is between quotes, and a quote inside it is written twice. */
    static List<String> cells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString().strip());
        return cells;
    }

    private static void say(String text, Object... values) {
        System.out.println(text.formatted(values));
    }
}
