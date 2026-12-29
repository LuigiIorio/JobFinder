package io.github.luigiiorio.jobfinder.sync;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.parser.Parser;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Reads the jobs of a site from its own pages: the list from the sitemap, which every site keeps for the search engines, and then
 * the page of each job (JobPage). The titles are in the addresses, so only the pages that can be for a developer are opened.
 */
final class JobPages {

    /**
     * An address has no capitals, accents or symbols ("C++ Tech Lead" is "c-tech-lead", "Engineer - Platform" is "engineer-platform"), and
     * there DeveloperTitleFilter can say no by mistake. So a job is opened also if its address has one word of each of these two lists:
     * then the filter looks at the real title, on the page. On 29 December 2026 it was one page opened for nothing out of four.
     */
    private static final Pattern SOMEBODY_WHO_BUILDS = Pattern.compile("engin|ingen|ingegn|inzyn|inzen|insinoor|developer|developpeu|desarrollad|desenvolved"
            + "|entwickler|ontwikkela|utveckla|utvikler|udvikler|sviluppator|kehitta|programm|programista|programator|vyvoj|architec|arkit|architek"
            + "|\\blead\\b|coder|devops|\\bsre\\b");
    private static final Pattern SOMETHING_MADE_WITH_CODE = Pattern.compile("software|soft|\\bsw\\b|logiciel|ohjelmisto|informati|\\bweb|back end|backend"
            + "|front end|frontend|full ?stack|mobile|android|\\bios\\b|game|plat+form|infra|cloud|kubernetes|linux|\\baws\\b|azure|\\bgcp\\b|devops|devsec"
            + "|\\bsre\\b|reliability|data|\\bai\\b|\\bia\\b|\\bki\\b|\\bml\\b|\\bllm|machine learning|deep learning|algorithm|analytics|research|deployed"
            + "|automation|embedded|security|cyber|blockchain|\\bc\\b|\\bcpp\\b|\\bnet\\b|dotnet|java|kotlin|scala|python|golang|\\bgo\\b|rust|ruby|php"
            + "|typescript|node|react|angular|\\bvue|salesforce|unity");

    private static final Pattern ADDRESS = Pattern.compile("<loc>\\s*(?:<!\\[CDATA\\[)?\\s*(.+?)\\s*(?:]]>)?\\s*</loc>");

    private final RestClient client;
    private final Pattern jobAddress;
    private final long pause;
    private long nextStart = System.nanoTime();

    /**
     * @param jobAddress how the path of a job is made, with two groups: "id", its number, and "words", its title
     * @param pause      the least time between the start of two requests, all the companies together
     */
    JobPages(RestClient.Builder builder, Pattern jobAddress, Duration pause) {
        this.client = builder.defaultHeader(HttpHeaders.USER_AGENT, RobotsTxt.OUR_NAME).build();
        this.jobAddress = jobAddress;
        this.pause = pause.toNanos();
    }

    private record Job(String id, String url, String words) {
    }

    /** @param host "careers.example.com" */
    List<FetchedPosting> read(String host, Predicate<String> textNeeded) {
        String site = "https://" + host;
        RobotsTxt robots = robots(site);
        List<FetchedPosting> postings = new ArrayList<>();
        int opened = 0;
        int withoutJob = 0;
        for (Job job : jobs(site, robots)) {
            if (!textNeeded.test(job.words()) && !canBeADeveloper(job.words())) {
                postings.add(new FetchedPosting(job.id(), job.words(), null, null, null, job.url(), null, null)); // only to count it
                continue;
            }
            String html;
            try {
                html = get(job.url());
            } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone e) {
                continue; // closed a moment ago
            }
            opened++;
            JobPage page = JobPage.of(html).orElse(null);
            if (page == null) {
                withoutJob++;
                // Without a title the sync does not save it, but it does not close the one that we have either. "noindex" does close it
                if (!JobPage.asksNotToBeShown(html)) {
                    postings.add(new FetchedPosting(job.id(), null, null, null, null, job.url(), null, null));
                }
            } else if (!page.isOver(Instant.now())) {
                FetchedPosting posting = page.posting(job.id(), job.url());
                postings.add(textNeeded.test(posting.title() == null ? "" : posting.title()) ? posting : posting.withoutText());
            }
        }
        if (opened > 0 && withoutJob == opened) {
            throw new IllegalStateException("None of the " + opened + " pages opened on " + host + " describes a job: the site has changed, or it does not want them on search engines");
        }
        return postings;
    }

    /** Without words there is only the page. */
    private static boolean canBeADeveloper(String words) {
        return words.isEmpty() || SOMEBODY_WHO_BUILDS.matcher(words).find() && SOMETHING_MADE_WITH_CODE.matcher(words).find();
    }

    private RobotsTxt robots(String site) {
        String text;
        try {
            text = get(site + "/robots.txt");
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone e) {
            text = ""; // no rules
        }
        return RobotsTxt.of(text);
    }

    private List<Job> jobs(String site, RobotsTxt robots) {
        if (!robots.allows("/sitemap.xml")) {
            throw new IllegalStateException("The robots.txt of " + site + " does not let us read the list of its pages");
        }
        String sitemap = get(site + "/sitemap.xml");
        if (!sitemap.contains("<urlset")) {
            throw new IllegalStateException("The sitemap of " + site + " is not a list of pages");
        }
        Map<String, Job> jobs = new LinkedHashMap<>(); // a page in two languages is one job
        int elsewhere = 0;
        int forbidden = 0;
        Matcher address = ADDRESS.matcher(sitemap);
        while (address.find()) {
            String url = Parser.unescapeEntities(address.group(1), false);
            String path = url.replaceFirst("(?i)^https?://[^/]+", "");
            Matcher job = jobAddress.matcher(path);
            if (!job.matches()) {
                continue;
            }
            if (!url.startsWith(site + "/")) {
                elsewhere++;
            } else if (!robots.allows(path)) {
                forbidden++;
            } else {
                String words = job.group("words") == null ? "" : job.group("words").replaceAll("[-_/]+", " ").strip();
                jobs.putIfAbsent(job.group("id"), new Job(job.group("id"), url, words));
            }
        }
        // An empty list would close all its jobs, as if there were none
        if (jobs.isEmpty() && elsewhere + forbidden > 0) {
            throw new IllegalStateException(forbidden > 0 ? "The robots.txt of " + site + " does not let us read its jobs"
                    : "The jobs of " + site + " are on another site");
        }
        return List.copyOf(jobs.values());
    }

    private String get(String url) {
        waitForMyTurn();
        return JobBoardHttp.text(client.get().uri(URI.create(url)));
    }

    private void waitForMyTurn() {
        long wait;
        synchronized (this) {
            long now = System.nanoTime();
            long start = Math.max(now, nextStart);
            nextStart = start + pause;
            wait = start - now;
        }
        try {
            Thread.sleep(Duration.ofNanos(wait));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
