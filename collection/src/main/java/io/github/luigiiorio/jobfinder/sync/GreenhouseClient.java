package io.github.luigiiorio.jobfinder.sync;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@Component
public class GreenhouseClient implements JobBoard {

    /**
     * On the site of these companies the link of a job does not open the job: a list of all the jobs, or a page that does not
     * exist (checked on all the companies on 28 December 2026). For them we use the page of the job on Greenhouse.
     */
    private static final Set<String> BROKEN_LINKS = Set.of("squarepointcapital", "form3", "platformsh");

    private final RestClient restClient;

    public GreenhouseClient() {
        this(JobBoardHttp.clientBuilder());
    }

    GreenhouseClient(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://boards-api.greenhouse.io/v1/boards").build();
    }

    @Override
    public AtsType type() {
        return AtsType.GREENHOUSE;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
        List<FetchedPosting> postings = JobReader.read(restClient, "/{board}/jobs?content=true", board, "jobs", GreenhouseJob.class,
                job -> toFetchedPosting(board, job), textNeeded);
        if (postings == null) {
            throw new IllegalStateException("Greenhouse returned no job list for board " + board);
        }
        return postings;
    }

    private static FetchedPosting toFetchedPosting(String board, GreenhouseJob job) {
        return new FetchedPosting(
                job.id() == null ? null : job.id().toString(),
                job.title(),
                job.location() == null ? null : job.location().name(),
                null, // no country code: only the text of the location
                // Greenhouse sends the HTML escaped (&lt;p&gt;): store it as normal HTML
                job.content() == null ? null : HtmlUtils.htmlUnescape(job.content()),
                url(board, job),
                job.first_published() == null ? null : job.first_published().toInstant(),
                null); // no common field for the work mode: every company has its own, with its own names
    }

    private static String url(String board, GreenhouseJob job) {
        return BROKEN_LINKS.contains(board) && job.id() != null
                ? "https://job-boards.greenhouse.io/embed/job_app?for=" + board + "&token=" + job.id() : job.absolute_url();
    }

    // Shape of the Greenhouse JSON: only the fields we need
    record GreenhouseJob(Long id, String title, String absolute_url, Location location, String content,
                         OffsetDateTime first_published) {
    }

    record Location(String name) {
    }
}
