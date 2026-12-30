package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@Component
public class LeverClient implements JobBoard {

    private final RestClient restClient;

    public LeverClient() {
        this(JobBoardHttp.clientBuilder(), "https://api.lever.co/v0/postings");
    }

    LeverClient(RestClient.Builder builder, String address) {
        this.restClient = builder.baseUrl(address).build();
    }

    @Override
    public AtsType type() {
        return AtsType.LEVER;
    }

    /** Its robots.txt asks for one request every second. */
    @Override
    public Duration pause() {
        return Duration.ofSeconds(1);
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
        List<FetchedPosting> postings = JobReader.read(restClient, "/{board}?mode=json", board, null, LeverPosting.class,
                LeverClient::toFetchedPosting, textNeeded);
        if (postings == null) {
            throw new IllegalStateException("Lever returned no job list for board " + board);
        }
        return postings;
    }

    private static FetchedPosting toFetchedPosting(LeverPosting posting) {
        return new FetchedPosting(
                posting.id(),
                posting.text(),
                location(posting),
                posting.country(),
                fullText(posting),
                posting.hostedUrl(),
                posting.createdAt() == null ? null : Instant.ofEpochMilli(posting.createdAt()),
                workMode(posting.workplaceType()));
    }

    /** Null if the company did not choose it ("unspecified"), or for a value never seen before. */
    private static WorkMode workMode(String workplaceType) {
        return switch (workplaceType) {
            case "remote" -> WorkMode.REMOTE;
            case "hybrid" -> WorkMode.HYBRID;
            case "onsite", "on-site" -> WorkMode.ONSITE;
            case null, default -> null;
        };
    }

    /** All the places of the posting, not only the main one: "Paris; Lyon". Some companies choose only the country: "France". */
    private static String location(LeverPosting posting) {
        Categories categories = posting.categories();
        if (categories != null && categories.allLocations() != null && !categories.allLocations().isEmpty()) {
            return String.join("; ", categories.allLocations());
        }
        if (categories != null && categories.location() != null && !categories.location().isBlank()) {
            return categories.location();
        }
        return posting.country() == null || posting.country().isBlank() ? null
                : Locale.of("", posting.country()).getDisplayCountry(Locale.ENGLISH);
    }

    /** Lever splits the text in parts, and the requirements are often in the lists: put them together again. */
    private static String fullText(LeverPosting posting) {
        StringBuilder html = new StringBuilder();
        append(html, posting.description());
        if (posting.lists() != null) {
            for (TextList list : posting.lists()) {
                if (list.text() != null) {
                    append(html, "<h3>" + HtmlUtils.htmlEscape(list.text(), "UTF-8") + "</h3>");
                }
                if (list.content() != null) {
                    append(html, "<ul>" + list.content() + "</ul>");
                }
            }
        }
        append(html, posting.additional());
        return html.toString();
    }

    private static void append(StringBuilder html, String part) {
        if (part != null && !part.isBlank()) {
            html.append(part).append('\n');
        }
    }

    // Shape of the Lever JSON: only the fields we need
    record LeverPosting(String id, String text, Categories categories, String country, String description,
                        List<TextList> lists, String additional, String hostedUrl, Long createdAt,
                        String workplaceType) {
    }

    record Categories(String location, List<String> allLocations) {
    }

    record TextList(String text, String content) {
    }
}
