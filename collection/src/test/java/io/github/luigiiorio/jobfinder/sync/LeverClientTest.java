package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** How a Lever answer becomes our postings. The answers are fake: no network. */
class LeverClientTest {

    @Test
    void readsAllThePartsOfAPosting() {
        FetchedPosting posting = fetch(json("""
                [{
                  "id": "a-1",
                  "text": "Java Developer",
                  "categories": {"location": "Paris", "allLocations": ["Paris", "Lyon"], "team": "Tech"},
                  "country": "FR",
                  "description": "<p>We build things.</p>",
                  "lists": [{"text": "You & us", "content": "<li>3+ years of Java</li>"}],
                  "additional": "<p>Remote is fine.</p>",
                  "hostedUrl": "https://jobs.lever.co/acme/a-1",
                  "createdAt": 1793722404349
                }]""")).getFirst();

        assertThat(posting.externalId()).isEqualTo("a-1");
        assertThat(posting.title()).isEqualTo("Java Developer");
        assertThat(posting.location()).isEqualTo("Paris; Lyon");
        assertThat(posting.country()).isEqualTo("FR");
        assertThat(posting.description()).isEqualTo("""
                <p>We build things.</p>
                <h3>You &amp; us</h3>
                <ul><li>3+ years of Java</li></ul>
                <p>Remote is fine.</p>
                """);
        assertThat(posting.url()).isEqualTo("https://jobs.lever.co/acme/a-1");
        assertThat(posting.publishedAt()).isEqualTo("2026-11-03T16:13:24.349Z");
    }

    @Test
    void missingFieldsStayEmptySoTheSyncCanSkipThePosting() {
        FetchedPosting posting = fetch(json("[{\"id\": \"a-1\", \"text\": \"Java Developer\"}]")).getFirst();

        assertThat(posting.location()).isNull();
        assertThat(posting.description()).isBlank();
        assertThat(posting.url()).isNull();
        assertThat(posting.publishedAt()).isNull();
    }

    @Test
    void readsTheWorkModeOnlyIfTheCompanyChoseIt() {
        assertThat(fetch(json("""
                [{"workplaceType": "remote"}, {"workplaceType": "hybrid"}, {"workplaceType": "onsite"}, {"workplaceType": "on-site"},
                 {"workplaceType": "unspecified"}, {"workplaceType": "on the moon"}, {}]""")))
                .extracting(FetchedPosting::workMode)
                .containsExactly(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE, WorkMode.ONSITE, null, null, null);
    }

    @Test
    void usesTheMainLocationWhenThereIsNoList() {
        FetchedPosting posting = fetch(json("[{\"id\": \"a-1\", \"categories\": {\"location\": \"Berlin\"}}]")).getFirst();

        assertThat(posting.location()).isEqualTo("Berlin");
    }

    /** All the French ads of Ippon are like this: without a place they were left out, 24 of them for developers. */
    @Test
    void usesTheCountryWhenThereIsNoPlace() {
        assertThat(fetch(json("""
                [{"country": "FR", "categories": {"team": "Data Engineering", "allLocations": []}}, {"country": "DE"},
                 {"categories": {"allLocations": []}}]""")))
                .extracting(FetchedPosting::location).containsExactly("France", "Germany", null);
    }

    @Test
    void boardWithNoPostingsIsNotAnError() {
        assertThat(fetch(json("[]"))).isEmpty();
    }

    /** These must be errors, not empty lists: a failed fetch closes nothing. */
    @Test
    void missingBoardAndAnswerWithoutAWholeListAreErrors() {
        assertThatThrownBy(() -> fetch(withResourceNotFound())).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> fetch(json("[{\"id\": \"a-1\"}, {\"id\": \"a-")))
                .isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> fetch(json("{\"error\": \"no\"}"))).isInstanceOf(IllegalStateException.class);
    }

    private static ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private static List<FetchedPosting> fetch(ResponseCreator answer) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.lever.co/v0/postings/acme?mode=json")).andRespond(answer);
        return new LeverClient(builder, "https://api.lever.co/v0/postings").fetchPostings("acme", title -> true);
    }
}
