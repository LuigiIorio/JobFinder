package io.github.luigiiorio.jobfinder.quality;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.analysis.QualityPosting;
import io.github.luigiiorio.jobfinder.analysis.QualityPostingRepository;
import io.github.luigiiorio.jobfinder.analysis.QualityReader;
import io.github.luigiiorio.jobfinder.analysis.QualityReading;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Ad;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The quality check: are at least 9 ads out of 10 read by Claude without a mistake?
 * It needs my answers, which are only in the database of my PC, so it runs only when asked, with the database on:
 * {@code ./mvnw test -Dtest=QualityCheckTest -Dquality.check=true -Dquality.round=1}. The report is in
 * target/quality-check-round-1.md. Round 2 in the same way. Without quality.round: all the ads.
 * It only reads: the database refuses every change, and Claude is never called.
 * Another database: {@code -Dquality.database=jdbc:postgresql://localhost:5433/jobfinder}.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=${quality.database:jdbc:postgresql://localhost:5432/jobfinder}",
        "spring.datasource.username=jobfinder",
        "spring.datasource.password=jobfinder",
        "spring.datasource.hikari.data-source-properties.options=-c default_transaction_read_only=on",
        "spring.flyway.enabled=false"
})
@EnabledIfSystemProperty(named = "quality.check", matches = "true", disabledReason = "it needs the answers in the database of my PC")
class QualityCheckTest {

    @Autowired
    QualityPostingRepository qualityPostingRepository;

    @Autowired
    QualityJudgmentRepository qualityJudgmentRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    QualityReader qualityReader;

    @Test
    @Transactional(readOnly = true)
    void atLeastNineAdsOutOfTenAreCorrect() throws Exception {
        String round = System.getProperty("quality.round", "");
        assertThat(round).as("quality.round").isIn("", "1", "2");
        String title = round.isEmpty() ? "all the ads" : "round " + round;
        Path report = Path.of("target", round.isEmpty() ? "quality-check.md" : "quality-check-round-" + round + ".md");

        QualityComparison comparison = comparison(round);
        Files.writeString(report, QualityReport.of(title, comparison));
        String headline = QualityReport.headline(comparison);
        System.out.println("Quality check, " + title + ": " + headline + ". Report: " + report.toAbsolutePath());

        assertThat(comparison.complete()).as(headline).isTrue();
        assertThat(comparison.score().reachesTheGoal()).as(headline).isTrue();
    }

    /** Only the ads with all my answers and with an answer of Claude to the instructions of today. */
    private QualityComparison comparison(String round) {
        Map<Long, QualityReading> readings = qualityReader.readings();
        List<QualityPosting> postings = qualityPostingRepository.findAllByOrderById();
        List<Integer> numbers = IntStream.rangeClosed(1, postings.size()).boxed() // the same as on the page
                .filter(number -> round.isEmpty() || round.equals("" + QualityReader.roundOf(number))).toList();
        List<Ad> ads = new ArrayList<>();
        for (int number : numbers) {
            QualityPosting posting = postings.get(number - 1);
            Map<JudgedFact, List<String>> mine = new EnumMap<>(JudgedFact.class);
            qualityJudgmentRepository.findByQualityPostingId(posting.getId())
                    .forEach(judgment -> mine.put(judgment.getFact(), judgment.getAnswer()));
            QualityReading reading = readings.get(posting.getId());
            if (reading != null && mine.size() == JudgedFact.values().length) {
                JobPosting original = jobPostingRepository.findById(posting.getJobPostingId()).orElseThrow();
                ads.add(new Ad(number, posting.getTitle(), original.getCompany().getName(), number % QualityService.BLIND_EVERY == 0,
                        QualityComparison.toFacts(mine), reading.getFacts(), reading.getProblem()));
            }
        }
        return new QualityComparison(numbers.size(), ads);
    }
}
