package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.util.List;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** The European server of Lever: the same answers from another address. */
@Component
public class LeverEuropeClient implements JobBoard {

    private final LeverClient lever;

    public LeverEuropeClient() {
        this(JobBoardHttp.clientBuilder());
    }

    LeverEuropeClient(RestClient.Builder builder) {
        this.lever = new LeverClient(builder, "https://api.eu.lever.co/v0/postings");
    }

    @Override
    public AtsType type() {
        return AtsType.LEVER_EUROPE;
    }

    @Override
    public List<FetchedPosting> fetchPostings(String board) {
        return lever.fetchPostings(board);
    }

    @Override
    public Duration pause() {
        return lever.pause();
    }
}
