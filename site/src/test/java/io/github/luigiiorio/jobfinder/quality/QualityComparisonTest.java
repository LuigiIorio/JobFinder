package io.github.luigiiorio.jobfinder.quality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Ad;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Difference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The comparison between my answers and the ones of Claude, both fake here. */
class QualityComparisonTest {

    private static final String EVIDENCE = "At least 5 years | with Java";

    private final Map<JudgedFact, List<String>> mine = new EnumMap<>(Map.of(
            JudgedFact.SOFTWARE_DEVELOPER, List.of("true"), JudgedFact.COUNTRIES, List.of("DE"), JudgedFact.CITIES, List.of("Berlin"),
            JudgedFact.WORK_MODE, List.of("HYBRID"), JudgedFact.MIN_YEARS, List.of("2"), JudgedFact.SENIORITY, List.of("JUNIOR"),
            JudgedFact.LANGUAGES, List.of("English"), JudgedFact.RESIDENCE, List.of()));

    @Test
    void theSameAnswersAreCorrect() {
        Ad ad = ad(1, mine);

        assertThat(ad.correct()).isTrue();
        assertThat(ad.levelDifference()).isEmpty();
        assertThat(ad.sameResult()).isTrue();
    }

    @Test
    void myAnswersBecomeTheFactsOfTheApp() {
        Facts facts = QualityComparison.toFacts(mine);

        for (JudgedFact fact : JudgedFact.values()) {
            assertThat(fact.of(facts)).as(fact.name()).isEqualTo(mine.get(fact));
        }
    }

    /** One mistake is enough, also when it changes none of the two searches: it could change the one of somebody else. */
    @ParameterizedTest
    @CsvSource({"SOFTWARE_DEVELOPER, false, false", "SOFTWARE_DEVELOPER, '', false", "COUNTRIES, US, false", "COUNTRIES, '', false",
            "CITIES, Munich, false", "CITIES, '', false", "MIN_YEARS, 5, false", "LANGUAGES, German, false", "RESIDENCE, true, false",
            "MIN_YEARS, 3, true", "LANGUAGES, '', true", "RESIDENCE, false, true", "WORK_MODE, REMOTE, true"})
    void oneMistakeMakesTheAdWrong(JudgedFact fact, String answer, boolean sameResult) {
        Ad ad = ad(1, with(fact, answer));

        assertThat(ad.correct()).isFalse();
        assertThat(ad.wrongAnswers()).extracting(Difference::fact).containsExactly(fact);
        assertThat(ad.sameResult()).isEqualTo(sameResult);
    }

    @Test
    void theLevelIsNotInTheScoreButIsReported() {
        Ad ad = ad(1, with(JudgedFact.SENIORITY, "SENIOR"));

        assertThat(ad.correct()).isTrue();
        assertThat(ad.levelDifference()).isPresent();
        assertThat(QualityReport.of("round 1", new QualityComparison(1, List.of(ad))))
                .contains("**1 of 1 (100%) correct.", "The same in 0 of 1 (0%).", "| JUNIOR | SENIOR |");
    }

    @Test
    void theOrderAndTheAccentsAreNotAMistake() {
        mine.put(JudgedFact.COUNTRIES, List.of("PL", "DE"));
        mine.put(JudgedFact.CITIES, List.of("Berlin", "Krakow"));
        Map<JudgedFact, List<String>> claude = new EnumMap<>(mine);
        claude.put(JudgedFact.COUNTRIES, List.of("DE", "PL"));
        claude.put(JudgedFact.CITIES, List.of("Kraków", "Berlin"));

        assertThat(ad(1, claude).correct()).isTrue();
    }

    /** One of two cities is not enough. */
    @Test
    void aMissingOrAnAddedAnswerIsAMistake() {
        Map<JudgedFact, List<String>> two = new EnumMap<>(mine);
        two.put(JudgedFact.CITIES, List.of("Berlin", "Munich"));
        assertThat(ad(1, two).correct()).isFalse();

        Map<JudgedFact, List<String>> one = new EnumMap<>(mine);
        mine.put(JudgedFact.CITIES, List.of("Berlin", "Munich"));
        assertThat(ad(1, one).correct()).isFalse();
    }

    /** The app would put it in "needs review", and I could judge it. */
    @Test
    void anAnswerThatCannotBeUsedIsWrong() {
        Ad ad = new Ad(1, "Developer", "Acme", false, QualityComparison.toFacts(mine), null, "made up sentence");

        assertThat(ad.correct()).isFalse();
        assertThat(ad.sameResult()).isFalse();
        assertThat(QualityReport.of("round 1", new QualityComparison(1, List.of(ad))))
                .contains("The answer of Claude cannot be used: made up sentence");
    }

    @ParameterizedTest
    @CsvSource({"50, 5, true", "50, 6, false", "25, 2, true", "25, 3, false"})
    void theGoalIsNineOutOfTen(int total, int wrong, boolean reached) {
        QualityComparison comparison = comparison(total, total, wrong);

        assertThat(comparison.score().good()).isEqualTo(total - wrong);
        assertThat(comparison.score().reachesTheGoal()).isEqualTo(reached);
    }

    @Test
    void withSomeAdsMissingTheCheckIsNotFinished() {
        QualityComparison comparison = comparison(25, 24, 0);

        assertThat(comparison.complete()).isFalse();
        assertThat(QualityReport.headline(comparison)).contains("NOT FINISHED, only 24 of 25");
        assertThat(new QualityComparison(0, List.of()).complete()).isFalse();
    }

    @Test
    void theReportSaysWhichAnswerIsWrongAndKeepsTheBlindAdsApart() {
        String report = QualityReport.of("round 1", comparison(10, 10, 1));

        assertThat(report).contains("# Quality check, round 1", "**9 of 10 (90%) correct. The goal is 9 out of 10: GOAL REACHED.**",
                "| Judged while seeing the answers of Claude | 7 of 8 (87%) |",
                "| Judged without seeing them | 2 of 2 (100%) |",
                "### [1. Developer 1, Acme](http://localhost:8080/quality-check/1)",
                "| Minimum years | 2 | 5 | \"At least 5 years \\| with Java\" |",
                "| Minimum years | 1 of 8 | 0 of 2 |",
                "| [5. Developer 5, Acme](http://localhost:8080/quality-check/5) | yes | none |",
                "| Both together |  | 9 of 10 (90%) | [1](http://localhost:8080/quality-check/1) |");
    }

    /** Claude reads 5 years instead of 2 in the first ones. */
    private QualityComparison comparison(int postings, int judged, int wrong) {
        return new QualityComparison(postings, IntStream.rangeClosed(1, judged)
                .mapToObj(number -> ad(number, number <= wrong ? with(JudgedFact.MIN_YEARS, "5") : mine)).toList());
    }

    private Ad ad(int number, Map<JudgedFact, List<String>> claude) {
        Facts facts = QualityComparison.toFacts(claude);
        Facts withOrigins = new Facts(facts.softwareDeveloper(), facts.countries(), facts.cities(), facts.minYears(), facts.seniority(),
                facts.requiredLanguages(), facts.residenceRequired(), facts.workMode(), null, List.of(),
                Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, EVIDENCE)));
        return new Ad(number, "Developer " + number, "Acme", number % QualityService.BLIND_EVERY == 0,
                QualityComparison.toFacts(mine), withOrigins, null);
    }

    /** What Claude says: like me, except for one fact. Empty: the ad does not say it. */
    private Map<JudgedFact, List<String>> with(JudgedFact fact, String answer) {
        Map<JudgedFact, List<String>> claude = new EnumMap<>(mine);
        claude.put(fact, answer.isEmpty() ? List.of() : List.of(answer));
        return claude;
    }
}
