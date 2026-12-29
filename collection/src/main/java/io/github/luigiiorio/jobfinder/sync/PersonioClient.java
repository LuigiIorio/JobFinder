package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

/**
 * Every company has a public file with all its jobs: https://developer.personio.de/docs/retrieving-open-job-positions
 * It does not have the whole ad: the text about the company, that often says how many days are in the office, and the salary are only
 * on the page of the job. So the list comes from the file, and the text of the jobs for a developer from their pages.
 */
@Component
public class PersonioClient implements JobBoard {

    private final RestClient restClient;
    private final Turns turns;

    public PersonioClient() {
        // Two requests for each company, and one for each job of a developer: the pause has to be between these
        this(JobBoardHttp.clientBuilder(), Duration.ofMillis(250));
    }

    PersonioClient(RestClient.Builder builder, Duration pause) {
        this.restClient = builder.build();
        this.turns = new Turns(pause);
    }

    @Override
    public AtsType type() {
        return AtsType.PERSONIO;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
        // Every company chooses if programs can read its page. A clear no: an empty list closes the jobs that we have
        RobotsTxt robots = robots(board);
        if (!robots.allows("/xml") || !robots.allows("/job/1")) {
            return List.of();
        }
        List<FetchedPosting> postings = new ArrayList<>();
        int opened = 0;
        int withoutText = 0;
        for (Element job : jobs(board)) {
            FetchedPosting posting = toFetchedPosting(board, job);
            if (posting.externalId() == null || !textNeeded.test(posting.title())) {
                postings.add(posting);
                continue;
            }
            String text;
            try {
                text = fullText(Jsoup.parse(get("https://{board}.jobs.personio.de/job/{id}", board, posting.externalId())));
            } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone e) {
                continue; // closed a moment ago
            }
            opened++;
            if (text == null) {
                withoutText++;
            }
            // Without a title the sync does not save it, but it does not close the one that we have either
            postings.add(new FetchedPosting(posting.externalId(), text == null ? null : posting.title(), posting.location(), null, text,
                    posting.url(), posting.publishedAt(), null));
        }
        if (opened > 0 && withoutText == opened) {
            throw new IllegalStateException("None of the " + opened + " pages opened on Personio for " + board + " has the text of the job: the site has changed");
        }
        return postings;
    }

    private RobotsTxt robots(String board) {
        try {
            return RobotsTxt.of(get("https://{board}.jobs.personio.de/robots.txt", board));
        } catch (HttpClientErrorException.NotFound e) {
            return RobotsTxt.of(""); // no rules
        }
    }

    /** Turns already waits before every request. */
    @Override
    public Duration pause() {
        return Duration.ZERO;
    }

    /** It takes about half an hour. */
    @Override
    public boolean isSlow() {
        return true;
    }

    private String get(String address, Object... values) {
        turns.waitForMine();
        return JobBoardHttp.text(restClient.get().uri(address, values));
    }

    private List<Element> jobs(String board) {
        String answer = get("https://{board}.jobs.personio.de/xml", board);
        // A cut answer has no end: an error, and not a short list
        if (!answer.contains("</workzag-jobs>") && !answer.contains("<workzag-jobs/>")) {
            throw new IllegalStateException("Personio returned no job list for board " + board);
        }
        return Jsoup.parse(answer, Parser.xmlParser()).select("workzag-jobs > position");
    }

    private static FetchedPosting toFetchedPosting(String board, Element job) {
        String id = text(job, "id");
        return new FetchedPosting(id, text(job, "name"), location(job), null, null,
                id == null ? null : "https://" + board + ".jobs.personio.de/job/" + id, publishedAt(text(job, "createdAt")), null);
    }

    /** All the offices, in the words of the company: "Berlin; Remote Germany". Some have only a name, like "Headquarter". */
    private static String location(Element job) {
        String all = Stream.concat(job.select("> office").stream(), job.select("> additionalOffices > office").stream())
                .map(office -> office.text().strip()).filter(office -> !office.isEmpty()).distinct().collect(Collectors.joining("; "));
        return all.isEmpty() ? null : all;
    }

    /**
     * What a person reads: the parts of the ad, the one about the company, and the short facts next to the title ("Full-time",
     * "60,000 - 80,000 € per year"). Not the place, that is in the file with all the offices. Null if there is no text.
     */
    private static String fullText(Document page) {
        StringBuilder html = new StringBuilder();
        for (Element part : page.select(".jb-description-item, .detail-content-block-about-us")) {
            String title = part.select(".detail-block-title").text();
            Element text = part.selectFirst(".rich-text-content");
            if (text != null && !text.text().isBlank()) {
                if (!title.isBlank()) {
                    html.append("<h3>").append(HtmlUtils.htmlEscape(title, "UTF-8")).append("</h3>\n");
                }
                html.append(text.html().strip()).append('\n');
            }
        }
        if (html.isEmpty()) {
            return null;
        }
        for (Element fact : page.select(".job-header .jb-attribute > :not([class*=Location])")) {
            html.append("<p>").append(HtmlUtils.htmlEscape(fact.text(), "UTF-8")).append("</p>\n");
        }
        return html.toString();
    }

    private static Instant publishedAt(String date) {
        try {
            return date == null ? null : OffsetDateTime.parse(date).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String text(Element parent, String name) {
        String text = parent.select("> " + name).text();
        return text.isBlank() ? null : text.strip();
    }
}
