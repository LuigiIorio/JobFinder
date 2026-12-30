package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** With a fake job board that answers as the real ones did on 29 December 2026. */
class OriginalAdTest {

    private final Map<String, Integer> answers = new HashMap<>();
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private HttpServer jobBoards;
    private OriginalAd originalAd;

    @BeforeEach
    void start() throws Exception {
        jobBoards = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        jobBoards.createContext("/", exchange -> {
            String address = exchange.getRequestURI().toString().substring(1);
            asked.add(address);
            int status = answers.getOrDefault(address, 200);
            if (status == 302) {
                exchange.getResponseHeaders().add("Location", "https://job-boards.greenhouse.io/acme?error=true");
            }
            if (status > 0) {
                exchange.sendResponseHeaders(status, -1);
            }
            exchange.close(); // 0: the job board breaks
        });
        jobBoards.start();
        originalAd = new OriginalAd(Duration.ofSeconds(5), "http://localhost:" + jobBoards.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        jobBoards.stop(0);
    }

    @Test
    void anOpenAdOpens() {
        for (String url : List.of("https://job-boards.greenhouse.io/acme/jobs/1", "https://job-boards.eu.greenhouse.io/acme/jobs/1",
                "https://jobs.ashbyhq.com/acme/a-1", "https://jobs.lever.co/acme/a-1", "https://jobs.eu.lever.co/acme/a-1")) {
            assertThat(addressOf(url)).isEqualTo(url);
        }
        assertThat(asked).hasSize(5);
    }

    @Test
    void aClosedAdDoesNotOpen() {
        answers.put("job-boards.greenhouse.io/acme/jobs/1", 302);
        answers.put("jobs.lever.co/acme/a-1", 404);
        answers.put("jobs.ashbyhq.com/acme/a-1", 404);
        answers.put("jobs.ashbyhq.com/acme/a-1?embed=js", 404);

        assertThat(addressOf("https://job-boards.greenhouse.io/acme/jobs/1")).isNull();
        assertThat(addressOf("https://jobs.lever.co/acme/a-1")).isNull();
        assertThat(addressOf("https://jobs.ashbyhq.com/acme/a-1")).isNull();
    }

    /** Helsing, FTMO and Lemonade: their page on Ashby is off, but the ad is open. */
    @Test
    void aCompanyWithoutItsPageOnTheJobBoardStillOpensTheAd() {
        answers.put("jobs.ashbyhq.com/acme/a-1", 404);

        assertThat(addressOf("https://jobs.ashbyhq.com/acme/a-1")).isEqualTo("https://jobs.ashbyhq.com/acme/a-1?embed=js");
    }

    /** The site of a company is never asked: Greenhouse knows if its ad is open. */
    @Test
    void theAdOnTheSiteOfTheCompanyIsAskedToGreenhouse() {
        answers.put("boards-api.greenhouse.io/v1/boards/acme/jobs/2", 404);

        assertThat(addressOf("https://acme.example.com/jobs?gh_jid=1")).isEqualTo("https://acme.example.com/jobs?gh_jid=1");
        assertThat(addressOf("https://acme.example.com/jobs?gh_jid=2")).isNull();
        assertThat(addressOf("https://acme.example.com/jobs/3")).isEqualTo("https://acme.example.com/jobs/3");
        assertThat(asked).containsExactly("boards-api.greenhouse.io/v1/boards/acme/jobs/1", "boards-api.greenhouse.io/v1/boards/acme/jobs/2");
    }

    @Test
    void ifTheJobBoardDoesNotSayItTheAdOpens() {
        answers.put("jobs.lever.co/acme/a-1", 0);
        answers.put("jobs.lever.co/acme/a-2", 429);
        answers.put("jobs.lever.co/acme/a-3", 503);

        for (int i = 1; i <= 3; i++) {
            assertThat(addressOf("https://jobs.lever.co/acme/a-" + i)).isEqualTo("https://jobs.lever.co/acme/a-" + i);
        }
    }

    /** The site cannot ask, but a browser can often open it anyway. */
    @Test
    void anAddressThatIsNotRightStillOpens() {
        assertThat(addressOf("https://jobs.lever.co/acme/100%")).isEqualTo("https://jobs.lever.co/acme/100%");
        assertThat(asked).isEmpty();
    }

    @Test
    void manyClicksOnTheSameJobAreOneQuestion() {
        addressOf("https://jobs.lever.co/acme/a-1");
        addressOf("https://jobs.lever.co/acme/a-1");

        assertThat(asked).hasSize(1);
    }

    private String addressOf(String url) {
        return originalAd.addressOf(new PostingName((long) url.hashCode(), "Java Developer", "Acme", url, null, "acme")).orElse(null);
    }
}
