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
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.message.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Which postings go to the reading, and what happens when a message cannot leave. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PostingOutboxTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    PostingOutbox postingOutbox;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    CompanyRepository companyRepository;

    @MockitoBean
    Messages messages;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        jobPostingRepository.deleteAll();
    }

    @Test
    void aPostingGoesOnceForEachVersion() {
        Long id = save("1").getId();

        postingOutbox.sendChanged();
        postingOutbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> message.id().equals(id) && message.open()));

        clearInvocations(messages);
        JobPosting posting = jobPostingRepository.findById(id).orElseThrow();
        posting.refresh(content("another text"), NOW);
        jobPostingRepository.save(posting);
        postingOutbox.sendChanged();
        postingOutbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> message.description().equals("another text")));

        clearInvocations(messages);
        posting = jobPostingRepository.findById(id).orElseThrow();
        posting.close(NOW);
        jobPostingRepository.save(posting);
        postingOutbox.sendChanged();
        postingOutbox.sendChanged();
        verify(messages).send(argThat((PostingMessage message) -> !message.open()));
    }

    @Test
    void aPostingClosedBeforeItWasEverSentDoesNotGo() {
        JobPosting posting = save("1");
        posting.close(NOW);
        jobPostingRepository.save(posting);

        postingOutbox.sendChanged();

        verify(messages, never()).send(any(PostingMessage.class));
    }

    /** Like a stop in the middle, or Kafka down: the ones already gone do not go again, the others are not lost. */
    @Test
    void whatCannotLeaveGoesAtTheNextCheck() {
        Long first = save("1").getId();
        Long second = save("2").getId();
        doThrow(new IllegalStateException("Kafka is down")).when(messages)
                .send(argThat((PostingMessage message) -> message != null && message.id().equals(second)));

        postingOutbox.sendChanged();

        assertThat(jobPostingRepository.findToSend()).containsExactly(second);

        clearInvocations(messages);
        doNothing().when(messages).send(any(PostingMessage.class));
        postingOutbox.sendChanged();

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
