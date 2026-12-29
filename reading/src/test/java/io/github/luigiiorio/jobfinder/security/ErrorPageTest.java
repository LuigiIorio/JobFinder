package io.github.luigiiorio.jobfinder.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Who writes an address of the reading by hand sees a page of the site, and not the one of the framework. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ErrorPageTest {

    @LocalServerPort
    int port;

    @Test
    void anAddressOpenedInABrowserHasAPageThatExplains() throws Exception {
        try (HttpClient browser = HttpClient.newHttpClient()) {
            HttpResponse<String> page = browser.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/analysis"))
                    .header("Accept", "text/html").build(), BodyHandlers.ofString());

            assertThat(page.body()).contains("This page cannot be opened").doesNotContain("Whitelabel");
        }
    }
}
