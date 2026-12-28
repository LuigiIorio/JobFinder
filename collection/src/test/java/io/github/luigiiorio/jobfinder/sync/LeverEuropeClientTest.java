package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The answers are the ones of Lever (LeverClientTest): here only what is different. */
class LeverEuropeClientTest {

    @Test
    void asksTheEuropeanServerOneRequestEverySecond() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build().expect(requestTo("https://api.eu.lever.co/v0/postings/prima?mode=json"))
                .andRespond(withSuccess("[{\"id\": \"a-1\", \"text\": \"Java Developer\"}]", MediaType.APPLICATION_JSON));
        LeverEuropeClient client = new LeverEuropeClient(builder);

        assertThat(client.fetchPostings("prima", title -> true)).extracting(FetchedPosting::externalId).containsExactly("a-1");
        assertThat(client.type()).isEqualTo(AtsType.LEVER_EUROPE);
        assertThat(client.pause()).isEqualTo(Duration.ofSeconds(1));
    }
}
