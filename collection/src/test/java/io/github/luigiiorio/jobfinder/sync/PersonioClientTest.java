package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** How the file of a company becomes our postings. The files are fake: no network. */
class PersonioClientTest {

    private static final String FILE = "https://acme.jobs.personio.de/xml";
    private static final String ROBOTS = "https://acme.jobs.personio.de/robots.txt";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PersonioClient client = new PersonioClient(builder);

    @Test
    void readsAllThePartsOfAnAd() {
        answers(FILE, file("""
                <position>
                    <id>7</id>
                    <subcompany>Acme GmbH</subcompany>
                    <office>München</office>
                    <additionalOffices><office>Remote Germany</office><office>München</office></additionalOffices>
                    <department>R&amp;D</department>
                    <name>Java Entwickler &amp; Architekt (m/w/d)</name>
                    <jobDescriptions>
                        <jobDescription><name>Ihre Aufgaben &amp; Ziele</name><value><![CDATA[<ul><li>Java &amp; Kotlin</li></ul>]]></value></jobDescription>
                        <jobDescription><name>Leer</name><value><![CDATA[ ]]></value></jobDescription>
                    </jobDescriptions>
                    <employmentType>working_student</employmentType>
                    <seniority>experienced</seniority>
                    <schedule>part-time</schedule>
                    <createdAt>2026-12-17T15:53:30+01:00</createdAt>
                </position>"""));

        assertThat(fetch(title -> true)).containsExactly(new FetchedPosting("7", "Java Entwickler & Architekt (m/w/d)", "München; Remote Germany", null, """
                <h3>Ihre Aufgaben &amp; Ziele</h3>
                <ul><li>Java &amp; Kotlin</li></ul>
                <p>Employment type: working student</p>
                <p>Schedule: part time</p>
                """, "https://acme.jobs.personio.de/job/7", Instant.parse("2026-12-17T14:53:30Z"), null));
    }

    /** The text is empty if the company wrote the ad only in English. The second file is asked only if a job that we need is like that. */
    @Test
    void takesTheEnglishTextWhereTheOtherOneIsMissing() {
        answers(FILE, file(position(1, "Java Entwickler", "Deutsch") + position(2, "Go Developer", "") + position(3, "Cook", "")));
        answers(FILE + "?language=en", file(position(1, "Java Developer", "English") + position(2, "Go Developer", "English")));

        assertThat(fetch(DeveloperTitleFilter::matches)).extracting(FetchedPosting::title, FetchedPosting::description).containsExactly(
                tuple("Java Entwickler", "Deutsch\n"), tuple("Go Developer", "English\n"), tuple("Cook", null));

        server.reset();
        answers(FILE, file(position(1, "Java Entwickler", "Deutsch") + position(3, "Cook", "")));
        fetch(DeveloperTitleFilter::matches);
        server.verify();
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
        answers(FILE, xml("<workzag-jobs>" + position(1, "Java Developer", "Text") + "<position><id>2</id>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("no job list");

        server.reset();
        answers(FILE, xml("<html>Welcome</html>"));
        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("no job list");
    }

    @Test
    void aCompanyThatDoesNotWantProgramsIsNotRead() {
        server.expect(requestTo(ROBOTS)).andRespond(withSuccess("User-agent: *\nDisallow: /", MediaType.TEXT_PLAIN));

        assertThatThrownBy(() -> fetch(title -> true)).hasMessageContaining("robots.txt");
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

    private static String position(int id, String name, String text) {
        return "<position><id>" + id + "</id><office>Berlin</office><name>" + name + "</name><jobDescriptions>"
                + (text.isEmpty() ? "" : "<jobDescription><value><![CDATA[" + text + "]]></value></jobDescription>") + "</jobDescriptions></position>\n";
    }

    private static ResponseCreator file(String positions) {
        return xml("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n\n<workzag-jobs>\n" + positions + "\n</workzag-jobs>");
    }

    private static ResponseCreator xml(String body) {
        return withSuccess(body.getBytes(StandardCharsets.UTF_8), MediaType.TEXT_XML); // it does not say that it is UTF-8
    }
}
