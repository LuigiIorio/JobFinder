package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.PostingOutbox;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DeliverySwitchTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    PostingOutbox postingOutbox;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    /** Also the closed ones: the message that says so could be the one left inside Kafka. */
    @Test
    void everythingGoesAgainOnlyWhenTheSwitchMoves() {
        JobPosting closed = new JobPosting(companyRepository.findAll().getFirst(), "1",
                new PostingContent("Backend Developer", "Berlin, Germany", "text", "https://example.com/1", NOW, null), NOW);
        Long id = jobPostingRepository.save(closed).getId();
        postingOutbox.sendChanged();
        jdbcTemplate.update("UPDATE job_posting SET closed_at = now()");
        postingOutbox.sendChanged();
        jdbcTemplate.update("UPDATE reading SET results = 2, results_sent = 2");
        try {
            start(false);
            assertThat(jobPostingRepository.findToSend()).isEmpty();

            start(true);
            assertThat(jobPostingRepository.findToSend()).containsExactly(id);
            assertThat(jdbcTemplate.queryForObject("SELECT results_sent FROM reading", Integer.class)).isZero();

            postingOutbox.sendChanged();
            start(true);
            assertThat(jobPostingRepository.findToSend()).isEmpty();
        } finally {
            start(false);
            jdbcTemplate.update("DELETE FROM reading");
            jobPostingRepository.deleteAll();
        }
    }

    private void start(boolean kafka) {
        new DeliverySwitch(jdbcTemplate, transactionTemplate, kafka);
    }
}
