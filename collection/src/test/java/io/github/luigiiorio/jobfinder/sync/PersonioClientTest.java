package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** How the file of a company and the pages of its jobs become our postings. They are fake: no network. */
class PersonioClientTest {

    private static final String FILE = "https://acme.jobs.personio.de/xml";
    private static final String PAGE = "https://acme.jobs.personio.de/job/";
    private static final String ROBOTS = "https://acme.jobs.personio.de/robots.txt";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PersonioClient client = new PersonioClient(builder, Duration.ZERO);

    /** The place and the date are in the file. The whole text, the one about the company and the salary are only on the page. */
    @Test
    void readsTheListFromTheFileAndTheTextFromThePage() {
        answers(FILE, file("""
                <position>
                    <id>7</id>
                    <subcompany>Acme GmbH</subcompany>
                    <office>München</office>
                    <additionalOffices><office>Remote Germany</office><office>München</office></additionalOffices>
                    <name>Java Entwickler &amp; Architekt (m/w/d)</name>
                    <jobDescriptions><jobDescription><name>Ihre Aufgaben</name><value><![CDATA[Java]]></value></jobDescription></jobDescriptions>
                    <createdAt>2026-12-17T15:53:30+01:00</createdAt>
                </position>"""));
        answers(PAGE + 7, page("""
                <div class="page_jobHeader__b job-header"><h1>Java Entwickler</h1><div class="detail-subtitle"><div class="x jb-attribute">
                  <div class="Item ItemLocation__MX4Xg"><svg></svg><span>München, +1</span></div>
                  <div class="Item"><svg></svg><span>Full-time</span></div>
                  <div class="Item ItemSalary__BRuw"><svg></svg><span>60,000 - 80,000 € per year</span></div>
                </div></div></div>
                <div class="page_jobDescription__1 detail-content-block">
                  <div class="jb-description-item"><h2 class="detail-block-title">Ihre Aufgaben &amp; Ziele</h2><div class="rich-text-content"><ul><li>Java &amp; Kotlin</li></ul></div></div>
                  <div class="jb-description-item"><h2 class="detail-block-title">Leer</h2><div class="rich-text-content"> </div></div>
                </div>
                <div class="detail-content-block detail-content-block-about-us"><h2 class="detail-block-title">Über uns</h2><div class="rich-text-content">Zwei Tage im Büro</div></div>"""));

        FetchedPosting posting = fetch(title -> true).getFirst();

        assertThat(posting.withoutText()).isEqualTo(new FetchedPosting("7", "Java Entwickler & Architekt (m/w/d)", "München; Remote Germany", null, null,
                "https://acme.jobs.personio.de/job/7", Instant.parse("2026-12-17T14:53:30Z"), null));
        assertThat(posting.description()).isEqualTo("""
                <h3>Ihre Aufgaben &amp; Ziele</h3>
                <ul>
                 <li>Java &amp; Kotlin</li>
                </ul>
                <h3>Über uns</h3>
                Zwei Tage im Büro
                <p>Full-time</p>
                <p>60,000 - 80,000 € per year</p>
                """);
    }

    @Test
    void opensOnlyThePagesOfTheJobsForADeveloper() {
        answers(FILE, file(position(1, "Java Entwickler") + position(2, "Cook")));
        answers(PAGE + 1, page(text("Java")));

        assertThat(fetch(DeveloperTitleFilter::matches)).extracting(FetchedPosting::title, FetchedPosting::description).containsExactly(
                tuple("Java Entwickler", "Java\n"), tuple("Cook", null));
        server.verify();
    }

    /** It closed after the file was made. The other one cannot be read: it is in the list, so the sync does not close it. */
    @Test
    void aClosedJobIsLeftOutAndAPageThatIsNotUnderstoodIsNot() {
        answers(FILE, file(position(1, "Developer") + position(2, "Developer") + position(3, "Developer")));
        answers(PAGE + 1, withResourceNotFound());
        answers(PAGE + 2, page("Welcome"));
        answers(PAGE + 3, page(text("Java")));

        assertThat(fetch(title -> true)).extracting(FetchedPosting::externalId, FetchedPosting::title)
                .containsExactly(tuple("2", null), tuple("3", "Developer"));
    }

    @Test
    void missingFieldsStayEmptySoTheSyncCanSkipThePosting() {
        answers(FILE, file("<position><createdAt>yesterday</createdAt></position>"));

        assertThat(fetch(title -> false)).containsExactly(new FetchedPosting(null, null, null, null, null, null, null, null));
    }

    @Test
    void aCompanyWithoutJobsIsNotAnError() {
        answers(FILE, file(""));

        assertThat(fetch(title -> true)).isEmpty();
    }

    /** These must be errors, not empty lists: a failed fetch closes nothing. */
    @Test
    void whatCannotBeReadIsAnError() {
        answers(FILE, withResourceNotFound());
        assertThatThrownBy(() -> fetch(title -> true)).isInstanceOf(HttpClientErrorException.NotFound.class);

        server.reset();
        answers(FILE, xml("<workzag-jobs>" + position(1, "Java Developer") + "<position><id>2</id>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("no job list");

        server.reset();
        answers(FILE, xml("<html>Welcome</html>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("no job list");

        server.reset();
        answers(FILE, file(position(1, "Java Developer")));
        answers(PAGE + 1, page("A new site"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("the site has changed");
    }

    /** A clear no closes also the jobs that we have. */
    @ParameterizedTest
    @ValueSource(strings = {"/", "/xml", "/job/"})
    void aCompanyThatDoesNotWantProgramsIsNotRead(String forbidden) {
        server.expect(requestTo(ROBOTS)).andRespond(withSuccess("User-agent: *\nDisallow: " + forbidden, MediaType.TEXT_PLAIN));

        assertThat(fetch(title -> true)).isEmpty();
        server.verify();
    }

    private List<FetchedPosting> fetch(Predicate<String> textNeeded) {
        return client.fetchPostings("acme", textNeeded);
    }

    private void answers(String address, ResponseCreator answer) {
        if (address.equals(FILE)) { // every company starts from here
            server.expect(requestTo(ROBOTS)).andRespond(withResourceNotFound());
        }
        server.expect(requestTo(address)).andRespond(answer);
    }

    private static String position(int id, String name) {
        return "<position><id>" + id + "</id><office>Berlin</office><name>" + name + "</name></position>\n";
    }

    private static String text(String text) {
        return "<div class=\"jb-description-item\"><div class=\"rich-text-content\">" + text + "</div></div>";
    }

    private static ResponseCreator page(String body) {
        return withSuccess(("<html><body>" + body + "</body></html>").getBytes(StandardCharsets.UTF_8), MediaType.TEXT_HTML);
    }

    private static ResponseCreator file(String positions) {
        return xml("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n\n<workzag-jobs>\n" + positions + "\n</workzag-jobs>");
    }

    private static ResponseCreator xml(String body) {
        return withSuccess(body.getBytes(StandardCharsets.UTF_8), MediaType.TEXT_XML); // it does not say that it is UTF-8
    }
}
