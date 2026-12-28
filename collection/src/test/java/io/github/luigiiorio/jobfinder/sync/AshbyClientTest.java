package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** How an Ashby answer becomes our postings. The answers are fake: no network. */
class AshbyClientTest {

    @Test
    void readsAPosting() {
        FetchedPosting posting = fetch(jobs("""
                {
                  "id": "a-1",
                  "title": "Java Developer",
                  "department": "Tech",
                  "employmentType": "FullTime",
                  "location": "Paris",
                  "address": {"postalAddress": {"addressLocality": "Paris", "addressRegion": "Île-de-France", "addressCountry": "France"}},
                  "secondaryLocations": [
                    {"location": "Lyon", "address": {"postalAddress": {"addressCountry": "France"}}},
                    {"location": "Paris", "address": null}],
                  "publishedAt": "2026-11-26T16:16:41.328+00:00",
                  "isListed": true,
                  "isRemote": true,
                  "workplaceType": "Hybrid",
                  "jobUrl": "https://jobs.ashbyhq.com/acme/a-1",
                  "applyUrl": "https://jobs.ashbyhq.com/acme/a-1/application",
                  "descriptionHtml": "<p>We build things.</p>",
                  "descriptionPlain": "We build things.",
                  "shouldDisplayCompensationOnJobPostings": true,
                  "compensation": {"compensationTierSummary": "€50K – €60K • R&D bonus", "compensationTiers": []}
                }""")).getFirst();

        assertThat(posting.externalId()).isEqualTo("a-1");
        assertThat(posting.title()).isEqualTo("Java Developer");
        assertThat(posting.location()).isEqualTo("Paris; Lyon");
        assertThat(posting.description()).isEqualTo("""
                <p>We build things.</p>
                <p>Employment type: Full time</p>
                <p>Compensation: €50K – €60K • R&amp;D bonus</p>""");
        assertThat(posting.url()).isEqualTo("https://jobs.ashbyhq.com/acme/a-1");
        assertThat(posting.publishedAt()).isEqualTo("2026-11-26T16:16:41.328Z");
        assertThat(posting.workMode()).isEqualTo(WorkMode.HYBRID);
    }

    /** The name of the place is free text. When it does not tell where it is, the address does. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "Berlin                | Berlin    | Germany       | Berlin",
            "Berlin Office         | Berlin    | Germany       | Berlin Office",
            "Headquarter           | Eindhoven | Netherlands   | Headquarter (Eindhoven, Netherlands)",
            "Metzingen / Riederich | Riederich | Germany       | Metzingen / Riederich (Germany)",
            "Remote                | New York  | United States | Remote (United States)",
            "Remote - Europe       | New York  | United States | Remote - Europe",
            "Remote, Global        | New York  | United States | Remote, Global",
            "Headquarter           | null      | null          | Headquarter",
            "Headquarter           | ''        | ' '           | Headquarter"})
    void theAddressIsAddedOnlyWhenTheNameDoesNotTellWhere(String name, String city, String country, String expected) {
        assertThat(fetch(jobs("""
                {"location": "%s", "address": {"postalAddress": {"addressLocality": %s, "addressCountry": %s}}}"""
                .formatted(name, quoted(city), quoted(country)))).getFirst().location()).isEqualTo(expected);
    }

    @Test
    void missingFieldsStayEmptySoTheSyncCanSkipThePosting() {
        FetchedPosting posting = fetch(jobs("{\"id\": \"a-1\", \"title\": \"Java Developer\", \"employmentType\": \"FullTime\"}")).getFirst();

        assertThat(posting.location()).isNull();
        assertThat(posting.description()).isNull();
        assertThat(posting.url()).isNull();
        assertThat(posting.publishedAt()).isNull();
    }

    @Test
    void aJobThatTheCompanyDoesNotListIsLeftOut() {
        assertThat(fetch(jobs("{\"id\": \"a-1\", \"isListed\": false}, {\"id\": \"a-2\", \"isListed\": true}, {\"id\": \"a-3\"}")))
                .extracting(FetchedPosting::externalId).containsExactly("a-2", "a-3");
    }

    @Test
    void aPayThatTheCompanyDoesNotShowIsNotShownHereEither() {
        FetchedPosting posting = fetch(jobs("""
                {"descriptionHtml": "<p>Text</p>", "shouldDisplayCompensationOnJobPostings": false,
                 "compensation": {"compensationTierSummary": "€50K"}}""")).getFirst();

        assertThat(posting.description()).isEqualTo("<p>Text</p>");
    }

    @Test
    void readsTheWorkModeOnlyIfTheCompanyChoseIt() {
        assertThat(fetch(jobs("""
                {"workplaceType": "Remote"}, {"workplaceType": "Hybrid"}, {"workplaceType": "OnSite"}, {"workplaceType": null},
                {"workplaceType": "OnTheMoon"}, {}""")))
                .extracting(FetchedPosting::workMode)
                .containsExactly(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE, null, null, null);
    }

    @Test
    void boardWithNoPostingsIsNotAnError() {
        assertThat(fetch(jobs(""))).isEmpty();
    }

    /** These must be errors, not empty lists: a failed fetch closes nothing. */
    @Test
    void missingBoardAndCutOrChangedAnswerAreErrors() {
        assertThatThrownBy(() -> fetch(withResourceNotFound())).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> fetch(json("{\"jobs\": [{\"id\": \"a-1\"}, {\"id\": \"a-"))).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> fetch(json("{\"postings\": []}"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> fetch(jobs("{\"location\": {\"name\": \"Berlin\"}}"))).isInstanceOf(RestClientException.class);
    }

    /** The name in the address of a job board can have spaces and dots. */
    @Test
    void writesTheNameOfTheBoardInTheAddress() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.ashbyhq.com/posting-api/job-board/acme%20platform%20inc.?includeCompensation=true"))
                .andRespond(jobs(""));

        assertThat(new AshbyClient(builder).fetchPostings("acme platform inc.", title -> true)).isEmpty();
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static ResponseCreator jobs(String jobs) {
        return json("{\"apiVersion\": \"1\", \"jobs\": [" + jobs + "]}");
    }

    private static ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private static List<FetchedPosting> fetch(ResponseCreator answer) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.ashbyhq.com/posting-api/job-board/acme?includeCompensation=true")).andRespond(answer);
        return new AshbyClient(builder).fetchPostings("acme", title -> true);
    }
}
