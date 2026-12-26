package io.github.luigiiorio.jobfinder.sync;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@Component
public class GreenhouseClient {

    private final RestClient restClient = RestClient.builder()
            .baseUrl("https://boards-api.greenhouse.io/v1/boards")
            .requestFactory(requestFactory())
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

    /** Without time limits, a job board that never answers would block the sync forever. */
    private static JdkClientHttpRequestFactory requestFactory() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(60));
        return factory;
    }

    private static FetchedPosting toFetchedPosting(GreenhouseJob job) {
        return new FetchedPosting(
                job.id() == null ? null : job.id().toString(),
                job.title(),
                job.location() == null ? null : job.location().name(),
                // Greenhouse sends the HTML escaped (&lt;p&gt;): store it as normal HTML
                job.content() == null ? null : HtmlUtils.htmlUnescape(job.content()),
                job.absolute_url(),
                job.first_published() == null ? null : job.first_published().toInstant());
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
