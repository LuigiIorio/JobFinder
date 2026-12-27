package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@Component
public class LeverClient {

    private final RestClient restClient;

    public LeverClient() {
        this(JobBoardHttp.clientBuilder());
    }

    LeverClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://api.lever.co/v0/postings").build();
    }

    /** Downloads all open postings of one board. Throws an exception if the board cannot be read. */
    public List<FetchedPosting> fetchPostings(String board) {
        LeverPosting[] postings = restClient.get()
                .uri("/{board}?mode=json", board)
                .retrieve()
                .body(LeverPosting[].class);

        if (postings == null) {
            throw new IllegalStateException("Lever returned no job list for board " + board);
        }
        return List.of(postings).stream().map(LeverClient::toFetchedPosting).toList();
    }

    private static FetchedPosting toFetchedPosting(LeverPosting posting) {
        return new FetchedPosting(
                posting.id(),
                posting.text(),
                location(posting.categories()),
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

    /** All the places of the posting, not only the main one: "Paris; Lyon". */
    private static String location(Categories categories) {
        if (categories == null) {
            return null;
        }
        List<String> all = categories.allLocations();
        return all == null || all.isEmpty() ? categories.location() : String.join("; ", all);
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
