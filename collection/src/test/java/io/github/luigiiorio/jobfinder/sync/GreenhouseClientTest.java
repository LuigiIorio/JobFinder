package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** How a Greenhouse answer becomes our postings. The answers are fake: no network. */
class GreenhouseClientTest {

    @Test
    void readsAPosting() {
        FetchedPosting posting = fetch("acme");

        assertThat(posting.externalId()).isEqualTo("42");
        assertThat(posting.title()).isEqualTo("Java Developer");
        assertThat(posting.location()).isEqualTo("Warsaw");
        assertThat(posting.description()).isEqualTo("<p>We build things.</p>");
        assertThat(posting.url()).isEqualTo("https://acme.example.com/jobs?gh_jid=42");
        assertThat(posting.publishedAt()).isEqualTo("2026-12-10T08:00:00Z");
    }

    /** Their own site opens the list of all the jobs, or an error. */
    @Test
    void aCompanyWithBrokenLinksGetsThePageOfTheJobOnGreenhouse() {
        assertThat(fetch("squarepointcapital").url())
                .isEqualTo("https://job-boards.greenhouse.io/embed/job_app?for=squarepointcapital&token=42");
    }

    /** The biggest companies have thousands of jobs, and their texts filled the memory. */
    @Test
    void theTextOfAJobThatIsNotNeededIsNotKept() {
        List<FetchedPosting> postings = fetchAll("{\"meta\": {\"total\": [2]}, \"jobs\": ["
                + "{\"id\": 1, \"title\": \"Cook\", \"content\": \"Long\", \"departments\": [{\"id\": 7}]},"
                + "{\"id\": 2, \"title\": \"Java Developer\", \"content\": \"Long\"}]}");

        assertThat(postings).extracting(FetchedPosting::externalId).containsExactly("1", "2");
        assertThat(postings).extracting(FetchedPosting::description).containsExactly(null, "Long");
    }

    /** Half a list must not close the jobs that are missing. */
    @Test
    void anAnswerWithoutAWholeListIsAnError() {
        assertThatThrownBy(() -> fetchAll("{\"jobs\": [{\"id\": 1, \"title\": \"Java Developer\"}")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> fetchAll("{\"jobs\": null}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> fetchAll("{\"error\": \"no\"}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> fetchAll("")).isInstanceOf(RuntimeException.class);
        assertThat(fetchAll("{\"jobs\": []}")).isEmpty();
    }

    private static List<FetchedPosting> fetchAll(String answer) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build().expect(requestTo("https://boards-api.greenhouse.io/v1/boards/acme/jobs?content=true"))
                .andRespond(withSuccess(answer, MediaType.APPLICATION_JSON));
        return new GreenhouseClient(builder).fetchPostings("acme", title -> title.contains("Developer"));
    }

    private static FetchedPosting fetch(String board) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/" + board + "/jobs?content=true")).andRespond(withSuccess("""
                {"jobs": [{"id": 42, "title": "Java Developer", "absolute_url": "https://acme.example.com/jobs?gh_jid=42",
                  "location": {"name": "Warsaw"}, "content": "&lt;p&gt;We build things.&lt;/p&gt;",
                  "first_published": "2026-12-10T03:00:00-05:00"}]}""", MediaType.APPLICATION_JSON));
        return new GreenhouseClient(builder).fetchPostings(board, title -> true).getFirst();
    }
}
