package io.github.luigiiorio.jobfinder.sync;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Common Crawl, the public index of the web: the companies whose page of jobs is in its last three crawls. It finds many companies
 * that are in no list.
 *
 * <p>An index is hundreds of files with all the addresses of the web in order, and one more that says what is in each piece of them.
 * So a few requests are enough: find the place, as in a dictionary, and read only those pieces. There is also a server that answers
 * questions (index.commoncrawl.org), but on 29 December 2026 it refused almost every request.
 */
class WebIndex implements CompanySource {

    private static final String ADDRESS = "https://data.commoncrawl.org/cc-index/collections/";
    private static final int CRAWLS = 3;
    private static final Pattern CRAWL = Pattern.compile("CC-MAIN-\\d{4}-\\d{2}");
    /** When the place is known this well, the rest is read in order. */
    private static final int NEAR = 100_000;

    /**
     * The sites where the companies of each job board are, one folder for each company. For a new job board: one line here.
     * The European Greenhouse is only another page: the ads are at the same address.
     * Of jobs.lever.co some crawls have nothing: it is normal.
     */
    private static final Map<String, AtsType> SITES = Map.of(
            "boards.greenhouse.io", AtsType.GREENHOUSE, "job-boards.greenhouse.io", AtsType.GREENHOUSE,
            "boards.eu.greenhouse.io", AtsType.GREENHOUSE, "job-boards.eu.greenhouse.io", AtsType.GREENHOUSE,
            "jobs.ashbyhq.com", AtsType.ASHBY, "jobs.lever.co", AtsType.LEVER, "jobs.eu.lever.co", AtsType.LEVER_EUROPE);
    private static final Set<String> NOT_COMPANIES = Set.of("robots.txt", "embed", "favicon.ico", "sitemap.xml", "assets", "users", "api", "_next");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final List<String> problems = new ArrayList<>();

    @Override
    public String name() {
        return "Common Crawl";
    }

    @Override
    public List<String> problems() {
        return problems;
    }

    @Override
    public Map<CompanyAddress, String> companies(FileCache files) {
        Map<CompanyAddress, String> companies = new HashMap<>();
        for (String crawl : lastCrawls(files)) {
            SITES.forEach((site, type) -> {
                try {
                    for (String slug : files.lines(crawl + "-" + site + ".txt", () -> String.join("\n", slugs(files, crawl, site)))) {
                        CompanyAddress address = CompanyAddress.of(type, slug);
                        if (!NOT_COMPANIES.contains(address.slug())) {
                            companies.putIfAbsent(address, address.slug());
                        }
                    }
                } catch (RuntimeException e) {
                    problems.add("Common Crawl did not answer about " + site + " in " + crawl + " (" + e.getMessage() + ")");
                }
            });
        }
        return companies;
    }

    private static List<String> lastCrawls(FileCache files) {
        TreeSet<String> crawls = new TreeSet<>(Collections.reverseOrder());
        files.lines(ADDRESS + "index.html", "web-index.html").forEach(line -> CRAWL.matcher(line).results().forEach(crawl -> crawls.add(crawl.group())));
        if (crawls.isEmpty()) {
            throw new IllegalStateException("its list of crawls has changed");
        }
        return crawls.stream().limit(CRAWLS).toList();
    }

    /** All the companies of a site, without the repeated ones. */
    private static Set<String> slugs(FileCache files, String crawl, String site) {
        String folder = ADDRESS + crawl + "/indexes/";
        String key = keyOf(site);
        Set<String> slugs = new TreeSet<>();
        for (Piece piece : pieces(files, folder + "cluster.idx", key)) {
            for (String line : unzipped(files.part(folder + piece.file(), piece.start(), piece.length()).bytes())) {
                int details = line.indexOf(" {"); // there is a "{" in some addresses too, but never a space
                if (line.startsWith(key) && details > 0) {
                    slugs.add(slugOf(JSON.readTree(line.substring(details)).path("url").asString()));
                }
            }
        }
        slugs.remove("");
        return slugs;
    }

    /** In the index "jobs.ashbyhq.com" is "com,ashbyhq,jobs)/": from the end, so that the pages of a site are together. */
    static String keyOf(String site) {
        List<String> parts = Arrays.asList(site.split("\\."));
        Collections.reverse(parts);
        return String.join(",", parts) + ")/";
    }

    /** Where some thousands of addresses in order are, from the first one on. */
    private record Piece(String first, String file, long start, int length) {

        /** "com,ashbyhq,jobs)/acme 20261206073050	cdx-00107.gz	711114904	681518	323560" */
        static Piece of(String line) {
            String[] cells = line.split("\t");
            return new Piece(cells[0], cells[1], Long.parseLong(cells[2]), Integer.parseInt(cells[3]));
        }
    }

    /** The pieces with an address that starts like this. The first ones can begin inside the piece before. */
    private static List<Piece> pieces(FileCache files, String index, String key) {
        long before = 0;
        long after = files.part(index, 0, 1).total();
        while (after - before > NEAR) {
            long middle = (before + after) / 2;
            List<Piece> there = wholeLines(files.part(index, middle, 5_000), true);
            if (!there.isEmpty() && there.getFirst().first().compareTo(key) < 0) {
                before = middle;
            } else {
                after = middle;
            }
        }
        List<Piece> found = new ArrayList<>();
        long start = before;
        while (true) {
            FileCache.Part part = files.part(index, start, 2 * NEAR);
            for (Piece piece : wholeLines(part, start > 0)) {
                if (piece.first().startsWith(key)) {
                    found.add(piece);
                } else if (piece.first().compareTo(key) < 0) {
                    found.clear();
                    found.add(piece);
                } else {
                    return found;
                }
            }
            if (start + part.bytes().length >= part.total()) {
                return found;
            }
            start += lastLineEnd(part.bytes()); // from the end of the last whole line, as if it was cut there
        }
    }

    private static List<Piece> wholeLines(FileCache.Part part, boolean cutAtTheStart) {
        String text = new String(part.bytes(), 0, lastLineEnd(part.bytes()) + 1, StandardCharsets.UTF_8);
        return text.lines().skip(cutAtTheStart ? 1 : 0).map(Piece::of).toList();
    }

    private static int lastLineEnd(byte[] bytes) {
        for (int i = bytes.length - 1; i >= 0; i--) {
            if (bytes[i] == '\n') {
                return i;
            }
        }
        throw new IllegalStateException("its index has changed");
    }

    private static List<String> unzipped(byte[] bytes) {
        try (GZIPInputStream unzipped = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return new String(unzipped.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** "https://jobs.ashbyhq.com/acme/123?a=b" is the page of the company acme. Empty if there is none. */
    static String slugOf(String address) {
        String path = address.replaceFirst("^https?://[^/]+", "").replaceFirst("[?#].*", "");
        String[] steps = path.split("/");
        return steps.length < 2 ? "" : decoded(steps[1]);
    }

    private static String decoded(String step) {
        try {
            return URLDecoder.decode(step.replace("+", "%2B"), StandardCharsets.UTF_8).strip();
        } catch (IllegalArgumentException e) {
            return ""; // "%zz": somebody wrote it by hand
        }
    }
}
