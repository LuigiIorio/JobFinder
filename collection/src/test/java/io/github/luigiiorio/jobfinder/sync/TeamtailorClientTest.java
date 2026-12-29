package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/** The site of a company, made of fake pages: no network. */
class TeamtailorClientTest {

    private static final String SITE = "https://careers.acme.com";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final TeamtailorClient client = new TeamtailorClient(builder, Duration.ZERO);

    @Test
    void opensOnlyTheJobsThatCanBeForADeveloper() {
        answers("/robots.txt", text("User-agent: *\nDisallow: /app/"));
        answers("/sitemap.xml", sitemap("/", "/jobs", "/jobs/1-java-developer", "/jobs/2-chef-de-partie", "/people/3-anna", "/fr/jobs/1-developpeur-java"));
        answers("/jobs/1-java-developer", job("Java Developer"));

        List<FetchedPosting> postings = fetch(DeveloperTitleFilter::matches);

        server.verify();
        assertThat(postings).extracting(FetchedPosting::externalId).containsExactly("1", "2"); // all of them, to count them
        assertThat(postings.getFirst().title()).isEqualTo("Java Developer");
        assertThat(postings.getFirst().url()).isEqualTo(SITE + "/jobs/1-java-developer");
        assertThat(postings.getFirst().description()).isEqualTo("<p>Text</p>");
        assertThat(postings.getLast().title()).isEqualTo("chef de partie");
        assertThat(postings.getLast().description()).isNull();
    }

    /** The addresses of these titles, without the capitals, the accents and the symbols that the title filter needs. */
    @ParameterizedTest
    @ValueSource(strings = {"c-tech-lead", "senior-net-utvecklare", "ingenieur-logiciel-h-f", "softwareentwickler-m-w-d", "staff-engineer-platform",
            "site-reliability-engineer-platform-reliability", "data-engineer-marketing-m-f-d", "programista-java", ""})
    void opensTheOnesInDoubt(String words) {
        String page = "/jobs/1" + (words.isEmpty() ? "" : "-" + words);
        site(page);
        answers(page, job("A title"));

        fetch(title -> false);

        server.verify();
    }

    @Test
    void theTextStaysOnlyIfTheRealTitleNeedsIt() {
        site("/jobs/1-software-sales-engineer");
        answers("/jobs/1-software-sales-engineer", job("Software Sales Engineer"));

        assertThat(fetch(DeveloperTitleFilter::matches).getFirst()).extracting(FetchedPosting::title, FetchedPosting::description)
                .containsExactly("Software Sales Engineer", null);
    }

    /** It closed after the list was made. The other one cannot be read: it is in the list, so the sync does not close it. The last one does not want to be shown. */
    @Test
    void aClosedJobIsLeftOutAndAPageThatIsNotUnderstoodIsNot() {
        site("/jobs/1-developer", "/jobs/2-developer", "/jobs/3-developer", "/jobs/4-developer");
        answers("/jobs/1-developer", withResourceNotFound());
        answers("/jobs/2-developer", text("<html>Welcome</html>"));
        answers("/jobs/3-developer", job("Developer"));
        answers("/jobs/4-developer", text("<head><meta name=\"robots\" content=\"noindex\"></head>"));

        assertThat(fetch(title -> true)).extracting(FetchedPosting::externalId, FetchedPosting::title)
                .containsExactly(tuple("2", null), tuple("3", "Developer"));
    }

    @Test
    void anAdWithItsLastDayInThePastIsLeftOut() {
        site("/jobs/1-developer");
        answers("/jobs/1-developer", text(page("\"title\": \"Developer\", \"validThrough\": \"2020-01-01\"")));

        assertThat(fetch(title -> true)).isEmpty();
    }

    @Test
    void aPageThatDoesNotSayHowItsLettersAreWrittenIsRight() {
        site("/jobs/1-developer");
        answers("/jobs/1-developer", withSuccess(page("\"title\": \"Développeur\"").getBytes(StandardCharsets.UTF_8), MediaType.TEXT_HTML));

        assertThat(fetch(title -> true)).extracting(FetchedPosting::title).containsExactly("Développeur");
    }

    @Test
    void aCompanyWithoutJobsIsNotAnError() {
        site("/", "/jobs");

        assertThat(fetch(title -> true)).isEmpty();
    }

    /** These must be errors, not empty lists: an empty list closes all the jobs of the company. */
    @Test
    void whatCannotBeReadIsAnError() {
        site("/jobs/1-developer");
        answers("/jobs/1-developer", text("<html>A new site</html>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("the site has changed");

        server.reset();
        answers("/robots.txt", text(""));
        answers("/sitemap.xml", text("<html>Welcome</html>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("not a list of pages");

        server.reset();
        answers("/robots.txt", text(""));
        answers("/sitemap.xml", withResourceNotFound());
        assertThatThrownBy(() -> fetch(title -> true)).isInstanceOf(HttpClientErrorException.NotFound.class);

        server.reset();
        answers("/robots.txt", text(""));
        answers("/sitemap.xml", text("<urlset><url><loc>https://acme.example.com/jobs/1-developer</loc></url></urlset>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("on another site");

        server.reset();
        site("/jobs/1-developer");
        answers("/jobs/1-developer", withServerError());
        assertThatThrownBy(() -> fetch(title -> true)).isInstanceOf(HttpServerErrorException.class);
    }

    /** BoardDownload waits a minute and tries again. */
    @Test
    void tooManyRequestsStopTheCompany() {
        site("/jobs/1-developer");
        answers("/jobs/1-developer", withTooManyRequests());

        assertThatThrownBy(() -> fetch(title -> true)).isInstanceOf(HttpClientErrorException.TooManyRequests.class);
    }

    @Test
    void theRobotsTxtIsRespected() {
        answers("/robots.txt", text("User-agent: *\nDisallow: /jobs/"));
        answers("/sitemap.xml", sitemap("/jobs/1-developer"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("robots.txt");

        server.reset();
        answers("/robots.txt", text("User-agent: *\nDisallow: /"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("robots.txt");

        server.reset();
        answers("/robots.txt", withServerError()); // it could forbid it: nobody knows
        assertThatThrownBy(() -> fetch(title -> true)).isInstanceOf(HttpServerErrorException.class);

        server.reset();
        answers("/robots.txt", withResourceNotFound()); // no rules
        answers("/sitemap.xml", sitemap("/jobs/1-developer"));
        answers("/jobs/1-developer", job("Developer"));
        assertThat(fetch(title -> true)).hasSize(1);
    }

    @Test
    void everyRequestWaitsForThePauseAndNotOnlyTheFirstOne() {
        site("/jobs/1-developer", "/jobs/2-developer");
        answers("/jobs/1-developer", job("Developer"));
        answers("/jobs/2-developer", job("Developer"));

        long start = System.nanoTime();
        new TeamtailorClient(builder, Duration.ofMillis(50)).fetchPostings("careers.acme.com", title -> true);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(150)); // four requests
    }

    private List<FetchedPosting> fetch(Predicate<String> textNeeded) {
        return client.fetchPostings("careers.acme.com", textNeeded);
    }

    private void site(String... pages) {
        answers("/robots.txt", text("User-agent: *\nDisallow: /app/"));
        answers("/sitemap.xml", sitemap(pages));
    }

    private void answers(String path, ResponseCreator answer) {
        server.expect(once(), requestTo(SITE + path)).andExpect(header("User-Agent", "JobFinder")).andRespond(answer);
    }

    private static ResponseCreator sitemap(String... pages) {
        return text(Stream.of(pages).map(page -> "<url>\n<loc>" + SITE + page + "</loc>\n</url>").collect(Collectors.joining("", "<urlset>", "</urlset>")));
    }

    private static ResponseCreator job(String title) {
        return text(page("\"title\": \"" + title + "\", \"description\": \"<p>Text</p>\""));
    }

    private static String page(String fields) {
        return "<html><script type=\"application/ld+json\">{\"@type\": \"JobPosting\", " + fields + "}</script></html>";
    }

    private static ResponseCreator text(String body) {
        return withSuccess(body, new MediaType("text", "html", StandardCharsets.UTF_8));
    }
}
