package io.github.luigiiorio.jobfinder.quality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.BlockCheck.Compared;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;

/** A wrong "not clear" must be in the report: it decides if the next block starts. The other rules are in BlockReaderTest. */
class BlockReportTest {

    private static final Side PAGE = new Side(List.of("HYBRID"), "Hybrid", true);
    private static final Side TEXT = new Side(List.of("REMOTE"), "This is a fully | remote role", false);

    @Test
    void notClearIsNotTheSameAsNotStatedOrAsOneOfItsSides() {
        Facts notClear = with(null, Map.of()).withDoubts(null, Map.of(Fact.WORK_MODE, List.of(PAGE, TEXT)));

        BlockReport silent = report(notClear, with(null, Map.of()));
        assertThat(silent.same()).isZero();
        assertThat(silent.write()).contains("| Home or office | not clear: HYBRID / REMOTE | not stated | job page: \"Hybrid\" / \"This is a fully \\| remote role\" | none: ");

        BlockReport oneSide = report(with(WorkMode.HYBRID, Map.of(Fact.WORK_MODE, new Origin(Origin.Source.STATED, "3 days in the office"))), notClear);
        assertThat(oneSide.same()).isZero();
        assertThat(oneSide.write()).contains("| Home or office | HYBRID | not clear: HYBRID / REMOTE | \"3 days in the office\" | job page: ");

        assertThat(report(notClear, with(null, Map.of()).withDoubts(null, Map.of(Fact.WORK_MODE, List.of(TEXT, PAGE)))).same()).isEqualTo(1);
    }

    @Test
    void residenceAndLanguagesHaveTheirSidesToo() {
        Facts notClear = with(null, Map.of()).withDoubts(null, Map.of(
                Fact.RESIDENCE, List.of(new Side(List.of("true"), "You live in Spain", false), new Side(List.of("false"), "We help you to move", false)),
                Fact.LANGUAGES, List.of(new Side(List.of("German", "English"), "German and English", false), new Side(List.of("English"), "Only English", false))));

        assertThat(report(notClear, with(null, Map.of())).write()).contains("| not clear: no / yes | not stated | \"You live in Spain\" / \"We help you to move\" |",
                "| not clear: English / English, German | not stated |");
    }

    /** The level is only for information, but two levels are not the same as one. */
    @Test
    void twoLevelsAreNotTheSameAsOne() {
        Facts mid = new Facts(true, List.of("DE"), List.of(), null, Seniority.MID, List.of(), null, null, null, List.of(), Map.of());

        BlockReport report = report(mid.withDoubts(Seniority.SENIOR, Map.of()), mid);

        assertThat(report.same()).isEqualTo(1);
        assertThat(report.write()).contains("Different in 1 ads of 1", "| Level | MID or SENIOR | MID |");
    }

    private static BlockReport report(Facts app, Facts other) {
        return new BlockReport(1, "claude-sonnet-5-6", "https://example.com", List.of(new Compared(1L, "Developer", "N26", app, other, null, false)));
    }

    private static Facts with(WorkMode workMode, Map<Fact, Origin> origins) {
        return new Facts(true, List.of("DE"), List.of(), null, null, List.of(), null, workMode, null, List.of(), origins);
    }
}
