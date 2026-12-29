package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;

/** How the page of a job becomes our posting. The pages are fake, made like the real ones of 29 December 2026. */
class JobPageTest {

    private static final String BERLIN = "\"jobLocation\": [{\"@type\": \"Place\", \"address\": {\"addressLocality\": \"Berlin\", \"addressCountry\": \"DE\"}}]";

    @Test
    void readsTheWholeAd() {
        FetchedPosting posting = read("""
                {"@context": "http://schema.org/", "@type": "JobPosting", "title": "R&amp;D Java Developer",
                 "description": "\\u003cp\\u003eWe build things.\\u003c/p\\u003e", "datePosted": "2026-12-01T10:00:00+01:00", "employmentType": "FULL_TIME",
                 "jobLocation": [{"@type": "Place", "address": {"@type": "PostalAddress", "addressLocality": "Berlin", "addressCountry": "DE"}},
                                 {"@type": "Place", "address": {"@type": "PostalAddress", "addressLocality": "Lyon", "addressCountry": "FR"}},
                                 {"@type": "Place", "address": {"@type": "PostalAddress", "addressLocality": "Berlin", "addressCountry": "DE"}}]}""", "");

        assertThat(posting).isEqualTo(new FetchedPosting("7", "R&D Java Developer", "Berlin, Germany; Lyon, France", "DE", "<p>We build things.</p>",
                "https://acme.example.com/jobs/7", Instant.parse("2026-12-01T09:00:00Z"), null));
    }

    /** On Teamtailor "CONTRACTOR" was written for programs next to "CDI", a permanent job, written for people. */
    @Test
    void addsWhatThePageShowsNextToTheTextAndNotTheKindOfContractForPrograms() {
        FetchedPosting posting = read(job("\"employmentType\": \"CONTRACTOR\", " + BERLIN), """
                <dl><dt>Statut à distance</dt> <dd> Hybride </dd> <dt>Type de contrat</dt><dd>CDI</dd><dt>Salaire</dt><dd>40 000 &lt; 50 000 €</dd><dt>Empty</dt><dd></dd><dt>LinkedIn Company Name</dt><dd>Acme</dd></dl>""");

        assertThat(posting.description()).isEqualTo("""
                <p>Text</p>
                <p>Statut à distance: Hybride</p>
                <p>Type de contrat: CDI</p>
                <p>Salaire: 40 000 &lt; 50 000 €</p>""");
        assertThat(posting.workMode()).isEqualTo(WorkMode.HYBRID);
    }

    @Test
    void readsTheWorkModeOnlyIfThePageSaysIt() {
        assertThat(read(job(BERLIN), "").workMode()).isNull();
        assertThat(read(job(BERLIN), "<dl><dt>Department</dt><dd>Hybrid Cloud</dd></dl>").workMode()).isNull();
        assertThat(read(job("\"jobLocationType\": \"TELECOMMUTE\", " + BERLIN), "").workMode()).isEqualTo(WorkMode.REMOTE);
    }

    /** Next to a place, "applicantLocationRequirements" is on Teamtailor the country of the company, not the one of the job. */
    @Test
    void aRemoteJobIsWhereItsPlacesAre() {
        String poland = "\"jobLocationType\": \"TELECOMMUTE\", \"applicantLocationRequirements\": {\"@type\": \"Country\", \"name\": \"Poland\"}";

        assertThat(read(job(poland + ", " + BERLIN), "").location()).isEqualTo("Berlin, Germany");
        assertThat(read(job(poland), "").location()).isEqualTo("Remote, Poland");
        assertThat(read(job("\"jobLocationType\": \"TELECOMMUTE\""), "").location()).isEqualTo("Remote");
    }

    @Test
    void understandsTheOtherWaysToWriteAPlace() {
        assertThat(read(job("\"jobLocation\": {\"address\": \"Berlin, Germany\"}"), "").location()).isEqualTo("Berlin, Germany");
        assertThat(read(job("\"jobLocation\": {\"address\": {\"addressLocality\": \"Berlin\", \"addressCountry\": {\"name\": \"Germany\"}}}"), "").location())
                .isEqualTo("Berlin, Germany");
        assertThat(read(job("\"jobLocation\": {\"address\": {\"addressRegion\": \"Bavaria\", \"addressCountry\": null}}"), "").location()).isEqualTo("Bavaria");
    }

    @Test
    void missingFieldsStayEmptySoTheSyncCanSkipThePosting() {
        FetchedPosting posting = read("{\"@type\": \"JobPosting\", \"datePosted\": \"soon\"}", "<dl><dt>Team</dt><dd>Tech</dd></dl>");

        assertThat(posting).isEqualTo(new FetchedPosting("7", null, null, null, null, "https://acme.example.com/jobs/7", null, null));
    }

    @Test
    void findsTheJobAmongTheOtherThingsForPrograms() {
        assertThat(JobPage.of(script("{broken") + script("{\"@graph\": [{\"@type\": \"Organization\"}, {\"@type\": [\"JobPosting\"]}]}"))).isPresent();
        assertThat(JobPage.of(script("[{\"@type\": \"WebSite\"}]") + "<p>No job here</p>")).isEmpty();
    }

    /** Knowit Sweden and Nexer do it with all their jobs (29 December 2026). */
    @Test
    void aPageThatDoesNotWantToBeFoundIsNotRead() {
        assertThat(JobPage.of("<head><meta name=\"robots\" content=\"noindex\"></head>" + script(job(BERLIN)))).isEmpty();
        assertThat(JobPage.of("<head><meta name=\"robots\" content=\"index, follow\"></head>" + script(job(BERLIN)))).isPresent();
    }

    @Test
    void anAdIsOverAfterItsLastDay() {
        Instant noon = Instant.parse("2026-12-29T12:00:00Z");

        assertThat(page(job("\"validThrough\": \"2026-12-29\"")).isOver(noon)).isFalse();
        assertThat(page(job("\"validThrough\": \"2026-12-28\"")).isOver(noon)).isTrue();
        assertThat(page(job("\"validThrough\": \"2026-12-29T10:00:00+01:00\"")).isOver(noon)).isTrue();
        assertThat(page(job(BERLIN)).isOver(noon)).isFalse();
    }

    private static String job(String fields) {
        return "{\"@type\": \"JobPosting\", \"title\": \"Java Developer\", \"description\": \"<p>Text</p>\", " + fields + "}";
    }

    private static JobPage page(String job) {
        return JobPage.of(script(job)).orElseThrow();
    }

    private static FetchedPosting read(String job, String page) {
        return JobPage.of("<html><body>" + page + script(job) + "</body></html>").orElseThrow().posting("7", "https://acme.example.com/jobs/7");
    }

    private static String script(String json) {
        return "<script type=\"application/ld+json\">" + json + "</script>";
    }
}
