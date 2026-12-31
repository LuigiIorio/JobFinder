package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.ProgrammingLanguage;
import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.analysis.ReadingStatusRepository;
import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/** The messages can arrive in any order, and twice: the site shows the same thing. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SiteCopyTest {

    private static final Instant FOUND = Instant.parse("2026-12-10T06:00:10Z");
    private static final Instant NEXT_SYNC = Instant.parse("2026-12-10T18:00:10Z");
    private static final MadeUpAd AD = MadeUpAd.of(7, "Java Developer", FOUND);
    private static final CompanyMessage COMPANY = new CompanyMessage(1L, "N26", AtsType.GREENHOUSE, "n26", FOUND, NEXT_SYNC, null, null, 80, null);

    @Autowired
    SiteCopy siteCopy;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JobPostingRepository postings;

    @Autowired
    AnalysisRepository analyses;

    @Autowired
    ReadingStatusRepository readings;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        analyses.deleteAll();
        postings.deleteAll();
        readings.deleteAll();
        companies.deleteAll();
    }

    @Test
    void inTheUsualOrder() {
        siteCopy.receive(COMPANY);
        siteCopy.receive(AD.message());
        assertThat(postings.findById(AD.id()).orElseThrow().getAnalysisStatus()).isEqualTo(AnalysisStatus.WAITING);
        siteCopy.receive(AD.read(facts(2), FOUND));

        assertThatItIsShown();
    }

    /** V26, on ads that were already here: two of GR8_TECH ask for "English, B2+ Ukrainian/Russian". */
    @Test
    void theSlashBetweenLanguagesIsReadAlsoInTheAdsAlreadyHere() throws Exception {
        assertThat(languagesAfterTheMigration("Upper-Intermediate+ English, B2+ Ukrainian/Russian.")).containsExactly("Ukrainian", "Russian");
        assertThat(languagesAfterTheMigration("English, Russian / Ukrainian")).containsExactly("Ukrainian", "Russian");
        assertThat(languagesAfterTheMigration("English, Ukrainian and Russian")).isEmpty();
        assertThat(languagesAfterTheMigration("English, and both Ukrainian/Russian")).isEmpty();
        assertThat(languagesAfterTheMigration("English, bilingual Ukrainian/Russian")).isEmpty();
        assertThat(languagesAfterTheMigration("English, Ukrainian/Russian, both written and spoken")).containsExactly("Ukrainian", "Russian");
        assertThat(languagesAfterTheMigration("English, Chinese (Mandarin/Russian", "English", "Chinese (Mandarin", "Russian"))
                .containsExactly("Chinese (Mandarin", "Russian");
    }

    private List<String> languagesAfterTheMigration(String sentence) throws Exception {
        return languagesAfterTheMigration(sentence, "English", "Ukrainian", "Russian");
    }

    private List<String> languagesAfterTheMigration(String sentence, String... required) throws Exception {
        Facts facts = new Facts(true, List.of("PL"), List.of(), null, null, List.of(required), null, null, null, List.of(),
                Map.of(Fact.LANGUAGES, new Origin(Origin.Source.STATED, sentence)));
        siteCopy.receive(AD.message());
        siteCopy.receive(AD.read(facts, FOUND));
        jdbc.update("UPDATE analysis SET alternative_languages = '{}'"); // as the app read it before
        jdbc.execute(new ClassPathResource("db/migration/V26__read_the_slash_between_languages.sql").getContentAsString(StandardCharsets.UTF_8));
        return analyses.findByJobPostingId(AD.id()).orElseThrow().getAlternativeLanguages();
    }

    @Test
    void inTheOppositeOrder() {
        siteCopy.receive(AD.read(facts(2), FOUND));
        assertThat(analyses.findOpenPostings()).isEmpty(); // there is no ad to show yet
        siteCopy.receive(AD.message());
        siteCopy.receive(COMPANY);

        assertThatItIsShown();
    }

    @Test
    void everythingTwice() {
        for (int i = 0; i < 2; i++) {
            siteCopy.receive(COMPANY);
            siteCopy.receive(AD.message());
            siteCopy.receive(AD.read(facts(2), FOUND));
        }

        assertThatItIsShown();
        assertThat(analyses.count()).isEqualTo(1);
    }

    /** Until the new text is read, the old facts stay with a warning. */
    @Test
    void aNewTextWaitsForItsReading() {
        inTheUsualOrder();
        MadeUpAd changed = AD.withText("<p>Now 5 years</p>");

        siteCopy.receive(changed.message());
        assertThat(shown().status()).isEqualTo(AnalysisStatus.WAITING);
        assertThat(shown().analysis().getMinYears()).isEqualTo(2);

        siteCopy.receive(changed.read(facts(5), NEXT_SYNC));
        assertThat(shown().status()).isEqualTo(AnalysisStatus.DONE);
        assertThat(shown().analysis().getMinYears()).isEqualTo(5);
    }

    /** Otherwise the warning would stay forever. */
    @Test
    void theAnswerAboutANewTextCanArriveBeforeTheText() {
        inTheUsualOrder();
        MadeUpAd changed = AD.withText("<p>Now 5 years</p>");

        siteCopy.receive(changed.read(facts(5), NEXT_SYNC));
        siteCopy.receive(changed.message());

        assertThat(shown().status()).isEqualTo(AnalysisStatus.DONE);
        assertThat(shown().analysis().getMinYears()).isEqualTo(5);
    }

    @Test
    void anAdThatClaudeCannotReadIsFailedInAnyOrder() {
        siteCopy.receive(new ReadingMessage(AD.id(), AD.message().contentHash(), AnalysisStatus.FAILED, null, null, null, null, null));
        siteCopy.receive(AD.message());

        assertThat(postings.findById(AD.id()).orElseThrow().getAnalysisStatus()).isEqualTo(AnalysisStatus.FAILED);
    }

    @Test
    void aClosedAdIsNotShownAndComesBackIfItOpensAgain() {
        inTheUsualOrder();

        siteCopy.receive(AD.closed(NEXT_SYNC).message());
        assertThat(analyses.findOpenPostings()).isEmpty();
        assertThat(analyses.findToShow(AD.id())).isPresent(); // its page still opens, for who applied

        siteCopy.receive(AD.message());
        assertThatItIsShown();
    }

    @Test
    void theProgrammingLanguagesArriveWithTheirSentence() {
        ProgrammingLanguage java = new ProgrammingLanguage("Java", 3, true);
        ProgrammingLanguage kotlin = new ProgrammingLanguage("Kotlin", null, true);
        Origin sentence = new Origin(Origin.Source.STATED, "3+ years of Java, or Kotlin");
        siteCopy.receive(AD.message());
        siteCopy.receive(AD.read(new Facts(true, List.of("DE"), List.of("Berlin"), null, null, List.of(), null, null, null, List.of("Java"),
                List.of(java, kotlin), Map.of(Fact.PROGRAMMING_LANGUAGES, sentence)), FOUND));

        Facts saved = analyses.findToShow(AD.id()).orElseThrow().facts();
        assertThat(saved.programmingLanguages()).containsExactly(java, kotlin);
        assertThat(saved.origins()).containsEntry(Fact.PROGRAMMING_LANGUAGES, sentence);
    }

    /** An open ad does not send a message at every sync: the one of its company is enough. */
    @Test
    void anOpenAdWasSeenAtTheLastSyncOfItsCompany() {
        siteCopy.receive(AD.message());
        siteCopy.receive(AD.read(facts(2), FOUND));
        assertThat(shown().lastSeenAt()).isEqualTo(FOUND);

        siteCopy.receive(COMPANY);
        assertThat(shown().lastSeenAt()).isEqualTo(NEXT_SYNC);
        assertThat(AnalyzedPosting.of(analyses.findToShow(AD.id()).orElseThrow()).lastSeenAt()).isEqualTo(NEXT_SYNC);

        siteCopy.receive(AD.closed(NEXT_SYNC).message());
        assertThat(AnalyzedPosting.of(analyses.findToShow(AD.id()).orElseThrow()).lastSeenAt()).isEqualTo(FOUND);
    }

    /** The list of the site is read again only when this answer changes: a change that it does not see would never be shown. */
    @Test
    void theVersionMovesWithEveryChange() {
        List<Runnable> changes = List.of(() -> siteCopy.receive(COMPANY),
                () -> siteCopy.receive(AD.message()),
                () -> siteCopy.receive(AD.read(facts(2), FOUND)),
                () -> siteCopy.receive(AD.read(facts(3), NEXT_SYNC)),
                () -> siteCopy.receive(new CompanyMessage(1L, "N26", AtsType.GREENHOUSE, "n26", FOUND, NEXT_SYNC.plusSeconds(1), null, null, 80, null)),
                () -> siteCopy.receive(AD.closed(NEXT_SYNC).message()),
                () -> siteCopy.receive(AD.message()),
                () -> jdbc.update("UPDATE analysis SET min_years = 4"),
                analyses::deleteAll);
        for (Runnable change : changes) {
            String before = analyses.version();
            assertThat(analyses.version()).isEqualTo(before);
            change.run();
            assertThat(analyses.version()).isNotEqualTo(before);
        }
    }

    private void assertThatItIsShown() {
        assertThat(shown().status()).isEqualTo(AnalysisStatus.DONE);
        assertThat(shown().company()).isEqualTo("N26");
        assertThat(shown().companySyncedAt()).isEqualTo(NEXT_SYNC);
        Facts saved = analyses.findToShow(AD.id()).orElseThrow().facts();
        assertThat(saved).isEqualTo(facts(2));
    }

    private AnalyzedPosting shown() {
        return analyses.findOpenPostings().getFirst();
    }

    private static Facts facts(int years) {
        return new Facts(true, List.of("DE"), List.of("Berlin"), years, null, List.of(), null, null, null, List.of("Java"),
                Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, years + " years")));
    }
}
