package io.github.luigiiorio.jobfinder.results;

import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Where "Apply" goes. The ads are checked twice a day, and some close in between: so at the click the site asks the job board if the ad
 * is still there. Only the three job boards are asked, never the site of a company: its address is written by somebody else.
 * If the job board does not answer in time, or answers something else, the visitor goes on to the ad: only a clear "it is not here" counts.
 */
@Component
class OriginalAd {

    private static final Logger log = LoggerFactory.getLogger(OriginalAd.class);

    /** Many clicks on the same job are one question. */
    private static final Duration KEPT_FOR = Duration.ofMinutes(10);
    private static final int MOST_KEPT = 1_000;

    private static final Pattern ON_A_JOB_BOARD = Pattern.compile(
            "https://(?<host>job-boards(\\.eu)?\\.greenhouse\\.io|jobs\\.ashbyhq\\.com|jobs(\\.eu)?\\.lever\\.co)/(?<path>[\\w.%-]+(/[\\w.%-]+)+)/?");
    /** The page of the job is on the site of the company, and this is its number on Greenhouse. */
    private static final Pattern GREENHOUSE_NUMBER = Pattern.compile("[?&]gh_jid=(\\d+)");
    private static final Pattern BOARD = Pattern.compile("[\\w-]+");

    private final Duration patience;
    private final String jobBoards;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final Map<Long, Answer> answers = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Answer> eldest) {
            return size() > MOST_KEPT;
        }
    };

    @Autowired
    OriginalAd() {
        this(Duration.ofSeconds(3), null);
    }

    /** @param jobBoards the address of a fake job board, for the tests. Null for the real ones */
    OriginalAd(Duration patience, String jobBoards) {
        this.patience = patience;
        this.jobBoards = jobBoards;
    }

    /** @param address empty if the ad is not there any more */
    private record Answer(Optional<String> address, Instant at) {
    }

    /** The address to open. Empty if the job board says that the ad is not there. */
    Optional<String> addressOf(PostingName posting) {
        synchronized (answers) {
            Answer known = answers.get(posting.id());
            if (known != null && Instant.now().isBefore(known.at().plus(KEPT_FOR))) {
                return known.address();
            }
        }
        try {
            Optional<String> address = ask(posting);
            synchronized (answers) {
                answers.put(posting.id(), new Answer(address, Instant.now()));
            }
            return address;
        } catch (IOException | IllegalArgumentException e) { // the second one: the company wrote an address that is not right, like ".../100%"
            log.info("The job board did not say if the ad {} is still open: {}", posting.id(), e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Optional.of(posting.url());
    }

    private Optional<String> ask(PostingName posting) throws IOException, InterruptedException {
        String url = posting.url();
        Matcher onAJobBoard = ON_A_JOB_BOARD.matcher(url);
        if (!onAJobBoard.matches()) {
            Matcher number = GREENHOUSE_NUMBER.matcher(url);
            boolean known = number.find() && posting.board() != null && BOARD.matcher(posting.board()).matches();
            return known && isGone(get("https://boards-api.greenhouse.io/v1/boards/" + posting.board() + "/jobs/" + number.group(1)))
                    ? Optional.empty() : Optional.of(url);
        }
        if (!isGone(get(url))) {
            return Optional.of(url);
        }
        if (onAJobBoard.group("host").equals("jobs.ashbyhq.com")) {
            // Some companies (Helsing, FTMO, Lemonade) show their jobs only inside their own site: there the job has this address
            String insideTheirSite = url + "?embed=js";
            if (get(insideTheirSite).statusCode() == 200) {
                return Optional.of(insideTheirSite);
            }
        }
        return Optional.empty();
    }

    /** A closed ad is a page that does not exist, or on Greenhouse the list of the jobs with "error" in the address. */
    private static boolean isGone(HttpResponse<Void> answer) {
        return answer.statusCode() == 404 || answer.statusCode() == 410
                || answer.statusCode() / 100 == 3 && answer.headers().firstValue("Location").orElse("").contains("error=true");
    }

    private HttpResponse<Void> get(String url) throws IOException, InterruptedException {
        URI address = URI.create(url);
        if (jobBoards != null) {
            address = URI.create(jobBoards + "/" + address.getHost() + address.getRawPath() + (address.getRawQuery() == null ? "" : "?" + address.getRawQuery()));
        }
        return http.send(HttpRequest.newBuilder(address).timeout(patience).header("User-Agent", "JobFinder").build(), BodyHandlers.discarding());
    }
}
