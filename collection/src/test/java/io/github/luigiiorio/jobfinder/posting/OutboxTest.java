package io.github.luigiiorio.jobfinder.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Which messages go to the other services, and what happens when a message cannot leave. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OutboxTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    Outbox outbox;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    Messages messages;

    @MockitoBean
    KafkaServer kafkaServer;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
        jdbcTemplate.update("UPDATE company SET failing_since = NULL, changes = 0, changes_sent = 0");
    }

    @Test
    void aPostingGoesOnceForEachVersion() {
        Long id = save("1").getId();

        outbox.sendChanged();
        outbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> message.id().equals(id) && message.open()));

        clearInvocations(messages);
        JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
        posting.refresh(content("another text"), NOW);
        jobPostingRepository.save(posting);
        outbox.sendChanged();
        outbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> message.description().equals("another text")));

        clearInvocations(messages);
        posting = jobPostingRepository.findById(id).orElseThrow();
        posting.close(NOW);
        jobPostingRepository.save(posting);
        outbox.sendChanged();
        outbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> !message.open()));
    }

    /** The text is the same, but the site shows these too. */
    @Test
    void aNewLinkGoesToo() {
        JobPosting posting = save("1");
        outbox.sendChanged();
        clearInvocations(messages);

        posting = jobPostingRepository.findById(posting.getId()).orElseThrow();
        posting.refresh(new PostingContent("Backend Developer", "Berlin, Germany", "text 1", "https://example.com/new", NOW, null), NOW);
        jobPostingRepository.save(posting);
        outbox.sendChanged();

        verify(messages).send(argThat((PostingMessage message) -> message.url().equals("https://example.com/new")));
    }

    /** The site shows when an ad was checked, so it hears about every sync. */
    @Test
    void aCompanyGoesAfterEverySync() {
        Company company = companyRepository.findAll().getFirst(); // any of them: the database gives them in no fixed order
        String name = company.getName();
        company.syncSucceeded(NOW, 12);
        companyRepository.save(company);
        outbox.sendChanged();
        outbox.sendChanged();
        verify(messages).send(argThat((CompanyMessage message) -> message.name().equals(name) && message.lastSyncedAt().equals(NOW)
                && message.failingSince() == null));
        clearInvocations(messages);

        company = companyRepository.findById(company.getId()).orElseThrow();
        company.syncFailed(NOW.plusSeconds(60), NOW);
        companyRepository.save(company);
        outbox.sendChanged();
        verify(messages).send(argThat((CompanyMessage message) -> message.failingSince().equals(NOW.plusSeconds(60))));
    }

    /** Like a stop in the middle, or Kafka down: the ones already gone do not go again, the others are not lost. */
    @Test
    void whatCannotLeaveGoesAtTheNextCheck() {
        Long first = save("1").getId();
        Long second = save("2").getId();
        doThrow(new IllegalStateException("Kafka is down")).when(messages)
                .send(argThat((PostingMessage message) -> message != null && message.id().equals(second)));

        outbox.sendChanged();

        assertThat(jobPostingRepository.findToSend()).containsExactly(second);

        clearInvocations(messages);
        doNothing().when(messages).send(any(PostingMessage.class));
        outbox.sendChanged();

        verify(messages, never()).send(argThat((PostingMessage message) -> message.id().equals(first)));
        assertThat(jobPostingRepository.findToSend()).isEmpty();
    }

    private JobPosting save(String id) {
        return jobPostingRepository.save(new JobPosting(companyRepository.findAll().getFirst(), id, content("text " + id), NOW));
    }

    private static PostingContent content(String description) {
        return new PostingContent("Backend Developer", "Berlin, Germany", description, "https://example.com/1", NOW, null);
    }
}
