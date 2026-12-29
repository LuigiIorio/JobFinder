package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Every company has its own site, on Teamtailor ("acme.teamtailor.com") or at its own address ("careers.acme.com"), always made in
 * the same way: a job is /jobs/ID-TITLE. So here the name of the board is the whole host.
 */
@Component
public class TeamtailorClient implements JobBoard {

    private static final Pattern JOB = Pattern.compile("(?:/[a-z]{2}(?:-[A-Za-z]{2})?)?/jobs/(?<id>\\d+)(?:-(?<words>[^/?#]*))?");

    private final JobPages pages;

    public TeamtailorClient() {
        // One request for each job, and not one for each company: the pause has to be between these
        this(JobBoardHttp.clientBuilder(), Duration.ofMillis(250));
    }

    TeamtailorClient(RestClient.Builder builder, Duration pause) {
        this.pages = new JobPages(builder, JOB, pause);
    }

    @Override
    public AtsType type() {
        return AtsType.TEAMTAILOR;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
        return pages.read(board, textNeeded);
    }

    /** JobPages already waits before every request. */
    @Override
    public Duration pause() {
        return Duration.ZERO;
    }

    @Override
    public boolean isSlow() {
        return true;
    }
}
