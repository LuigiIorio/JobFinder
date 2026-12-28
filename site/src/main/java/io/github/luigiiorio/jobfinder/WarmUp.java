package io.github.luigiiorio.jobfinder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * Right after the start Java is slow: the first page took more than 3 seconds online. So the site first opens its own pages a few
 * times. Until this ends it does not say that it is ready, and the load balancer sends the visitors to the copy that was there before.
 */
@Component
@ConditionalOnBooleanProperty("jobfinder.warm-up")
class WarmUp implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WarmUp.class);

    private static final int TIMES = 15;
    /** Something is wrong: better a slow page than a site that never starts. */
    private static final Duration ENOUGH = Duration.ofSeconds(60);
    private static final List<String> PAGES = List.of("/?days=7", "/?page=2", "/how-jobfinder-works", "/login");
    private static final Pattern AD = Pattern.compile("/postings/\\d+");

    private final int port;

    WarmUp(@Value("${server.port:8080}") int port) {
        this.port = port;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        Instant start = Instant.now();
        try (HttpClient browser = HttpClient.newHttpClient()) {
            for (int i = 0; i < TIMES && Instant.now().isBefore(start.plus(ENOUGH)); i++) {
                String home = open(browser, "/");
                for (String page : PAGES) {
                    open(browser, page);
                }
                for (String ad : AD.matcher(home).results().map(MatchResult::group).distinct().skip(i).limit(1).toList()) {
                    open(browser, ad);
                    open(browser, ad + "/panel");
                }
            }
            log.info("Pages warmed up in {} s", Duration.between(start, Instant.now()).toSeconds());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("The pages are not warmed up, the first visitors will wait more: {}", e.toString());
        }
    }

    private String open(HttpClient browser, String page) throws IOException, InterruptedException {
        return browser.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + page)).timeout(Duration.ofSeconds(20)).build(),
                BodyHandlers.ofString()).body();
    }
}
