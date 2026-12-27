package io.github.luigiiorio.jobfinder.sync;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@Component
public class GreenhouseClient {

    private final RestClient restClient = JobBoardHttp.clientBuilder()
            .baseUrl("https://boards-api.greenhouse.io/v1/boards")
            .build();

    /** Downloads all open postings of one board. Throws an exception if the board cannot be read. */
    public List<FetchedPosting> fetchPostings(String board) {
        Response response = restClient.get()
                .uri("/{board}/jobs?content=true", board)
                .retrieve()
                .body(Response.class);

        if (response == null || response.jobs() == null) {
            throw new IllegalStateException("Greenhouse returned no job list for board " + board);
        }
        return response.jobs().stream().map(GreenhouseClient::toFetchedPosting).toList();
    }

    private static FetchedPosting toFetchedPosting(GreenhouseJob job) {
        return new FetchedPosting(
                job.id() == null ? null : job.id().toString(),
                job.title(),
                job.location() == null ? null : job.location().name(),
                null, // no country code: only the text of the location
                // Greenhouse sends the HTML escaped (&lt;p&gt;): store it as normal HTML
                job.content() == null ? null : HtmlUtils.htmlUnescape(job.content()),
                job.absolute_url(),
                job.first_published() == null ? null : job.first_published().toInstant(),
                null); // no common field for the work mode: every company has its own, with its own names
    }

    // Shape of the Greenhouse JSON: only the fields we need
    record Response(List<GreenhouseJob> jobs) {
    }

    record GreenhouseJob(Long id, String title, String absolute_url, Location location, String content,
                         OffsetDateTime first_published) {
    }

    record Location(String name) {
    }
}
