package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

/** Every company has a public file with all its jobs and their whole text: https://developer.personio.de/docs/retrieving-open-job-positions */
@Component
public class PersonioClient implements JobBoard {

    private final RestClient restClient;

    public PersonioClient() {
        this(JobBoardHttp.clientBuilder());
    }

    PersonioClient(RestClient.Builder builder) {
        this.restClient = builder.build();
    }

    @Override
    public AtsType type() {
        return AtsType.PERSONIO;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
        // Every company chooses if programs can read its page: some of them say no
        if (!robots(board).allows("/xml")) {
            throw new IllegalStateException("The robots.txt of " + board + " on Personio does not let us read its jobs");
        }
        List<Element> jobs = jobs("https://{board}.jobs.personio.de/xml", board);
        // An ad written only in English has an empty text here: the file in English has it
        Map<String, Element> inEnglish = new HashMap<>();
        if (jobs.stream().anyMatch(job -> fullText(job) == null && textNeeded.test(text(job, "name")))) {
            jobs("https://{board}.jobs.personio.de/xml?language=en", board).forEach(job -> inEnglish.put(text(job, "id"), job));
        }
        return jobs.stream().map(job -> fullText(job) == null ? inEnglish.getOrDefault(text(job, "id"), job) : job)
                .map(job -> toFetchedPosting(board, job))
                .map(posting -> textNeeded.test(posting.title()) ? posting : posting.withoutText()).toList();
    }

    private RobotsTxt robots(String board) {
        try {
            return RobotsTxt.of(JobBoardHttp.text(restClient.get().uri("https://{board}.jobs.personio.de/robots.txt", board)));
        } catch (HttpClientErrorException.NotFound e) {
            return RobotsTxt.of(""); // no rules
        }
    }

    /** Each company takes two or three requests: this makes 4 a second at most. */
    @Override
    public Duration pause() {
        return Duration.ofMillis(700);
    }

    /** With this pause it takes about half an hour. */
    @Override
    public boolean isSlow() {
        return true;
    }

    private List<Element> jobs(String address, String board) {
        String answer = JobBoardHttp.text(restClient.get().uri(address, board));
        // A cut answer has no end: an error, and not a short list
        if (!answer.contains("</workzag-jobs>") && !answer.contains("<workzag-jobs/>")) {
            throw new IllegalStateException("Personio returned no job list for board " + board);
        }
        return Jsoup.parse(answer, Parser.xmlParser()).select("workzag-jobs > position");
    }

    private static FetchedPosting toFetchedPosting(String board, Element job) {
        String id = text(job, "id");
        return new FetchedPosting(id, text(job, "name"), location(job), null, fullText(job),
                id == null ? null : "https://" + board + ".jobs.personio.de/job/" + id, publishedAt(text(job, "createdAt")), null);
    }

    /** All the offices, in the words of the company: "Berlin; Remote Germany". Some have only a name, like "Headquarter". */
    private static String location(Element job) {
        String all = Stream.concat(job.select("> office").stream(), job.select("> additionalOffices > office").stream())
                .map(office -> office.text().strip()).filter(office -> !office.isEmpty()).distinct().collect(Collectors.joining("; "));
        return all.isEmpty() ? null : all;
    }

    /** The text is in parts, each one with its title. Then what the page shows next to the title of the job. Null if there is no text. */
    private static String fullText(Element job) {
        StringBuilder html = new StringBuilder();
        for (Element part : job.select("> jobDescriptions > jobDescription")) {
            String text = part.select("> value").text();
            if (!text.isBlank()) {
                String title = text(part, "name");
                if (title != null) {
                    html.append("<h3>").append(HtmlUtils.htmlEscape(title, "UTF-8")).append("</h3>\n");
                }
                html.append(text.strip()).append('\n');
            }
        }
        if (html.isEmpty()) {
            return null;
        }
        appendLine(html, "Employment type", words(text(job, "employmentType")));
        appendLine(html, "Schedule", words(text(job, "schedule")));
        return html.toString();
    }

    private static void appendLine(StringBuilder html, String label, String value) {
        if (value != null) {
            html.append("<p>").append(label).append(": ").append(HtmlUtils.htmlEscape(value, "UTF-8")).append("</p>\n");
        }
    }

    /** "working_student" -> "working student" */
    private static String words(String code) {
        return code == null ? null : code.replaceAll("[_-]", " ");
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
