package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Place;
import io.github.luigiiorio.jobfinder.message.KafkaServer;
import io.github.luigiiorio.jobfinder.message.Messages;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The corrections of the ads, new and already read, on a real PostgreSQL and with a made-up Claude. */
@SpringBootTest(properties = {"jobfinder.analysis.again.max-dollars=0.05", "jobfinder.analysis.batch.check-every=1h"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FactsCorrectionTest {

    private static final Instant NOW = Instant.parse("2026-12-28T06:00:10Z");
    private static final String FOUR_CITIES = "Berlin Office; Iasi Office; London Office; Dublin";

    @Autowired
    FactsCorrection factsCorrection;

    @Autowired
    BlockReader blockReader;

    @Autowired
    BatchReader batchReader;

    @Autowired
    ReadingList readingList;

    @Autowired
    ReadingRepository readingRepository;

    @Autowired
    ReadingBatchRepository batchRepository;

    @Autowired
    ReadingBatchPostingRepository batchPostingRepository;

    @Autowired
    AnalysisDayRepository analysisDayRepository;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    Messages messages;

    @MockitoBean
    KafkaServer kafkaServer;

    @MockitoBean
    ClaudeClient claudeClient;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        batchPostingRepository.deleteAll();
        batchRepository.deleteAll();
        readingRepository.deleteAll();
        analysisDayRepository.deleteAll();
    }

    /** From the batch to the message for the site: an unknown country and a city that Claude left out, in the same answer. */
    @Test
    void aNewAdIsSavedWithoutTheUnknownCountryAndWithAllItsCities() {
        MadeUpBatches claude = new MadeUpBatches(claudeClient);
        claude.answers = text -> new ClaudeClient.Answer(TestAnswers.withPlace(
                new Place(AnswerSource.INFERRED, "The offices of the text.", List.of("DE", "GB", "RO", "XK"), List.of("Berlin", "London", "Iasi"))),
                null, MadeUpBatches.USAGE);
        readingList.receive(ad(1, FOUR_CITIES));

        batchReader.send(List.of(1L), ReadingBatch.Purpose.NEW, null, 10);
        blockReader.check();

        assertThat(claude.adsSent()).isEqualTo(1);
        assertThat(reading(1).getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(reading(1).getFacts().countries()).containsExactly("DE", "GB", "RO", "IE");
        assertThat(reading(1).getFacts().cities()).containsExactly("Berlin", "London", "Iasi", "Dublin");
        verify(messages).send(argThat((ReadingMessage message) -> message.facts().cities().contains("Dublin")));
        assertThat(factsCorrection.preview()).isEmpty();
    }

    @Test
    void theAdsAlreadyReadAreCorrectedWithoutClaude() throws Exception {
        read(1, FOUR_CITIES);
        read(2, "Berlin, Germany");
        read(3, FOUR_CITIES);
        readingList.receive(MadeUpAd.closed(ad(3, FOUR_CITIES)));
        Reading before = reading(1);

        mockMvc.perform(get("/analysis/blocks/corrections")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/analysis/blocks/corrections")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analysis/blocks/corrections").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].postingId").value(1))
                .andExpect(jsonPath("$[0].changes[0]").value(
                        "place: DE, GB, RO / Berlin, London, Iasi -> DE, GB, RO, IE / Berlin, London, Iasi, Dublin"));
        assertThat(reading(1).getFacts()).isEqualTo(before.getFacts());
        verify(messages, never()).send(any(ReadingMessage.class));

        mockMvc.perform(post("/analysis/blocks/corrections").with(httpBasic("admin", "local"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        assertThat(reading(1).getFacts().cities()).containsExactly("Berlin", "London", "Iasi", "Dublin");
        assertThat(reading(1).getFacts().seniority()).isEqualTo(before.getFacts().seniority());
        assertThat(reading(1).isToRead(Instructions.HASH)).isFalse();
        verify(messages).send(argThat((ReadingMessage message) -> message.postingId() == 1 && message.facts().countries().contains("IE")
                && message.readAt().equals(NOW)));
        assertThat(factsCorrection.save()).isEmpty();
        verifyNoInteractions(claudeClient);
    }

    /** A reading saved before the correction existed, and already sent to the site. */
    private void read(int number, String location) {
        readingList.receive(ad(number, location));
        Reading reading = reading(number);
        Facts facts = new Facts(true, List.of("DE", "GB", "RO"), List.of("Berlin", "London", "Iasi"), 2, Seniority.JUNIOR, List.of("English"),
                null, null, null, List.of("Java"), Map.of(Fact.PLACE, new Origin(Origin.Source.INFERRED, "The offices of the text.")));
        reading.done(reading.getContentHash(), facts, "claude-opus-5-6", Instructions.HASH, NOW);
        readingRepository.markSent(readingRepository.save(reading).getPostingId(), 1);
    }

    private Reading reading(long id) {
        return readingRepository.findById(id).orElseThrow();
    }

    private static PostingMessage ad(int number, String location) {
        PostingMessage berlin = MadeUpAd.of(number, "Backend Developer", TestAnswers.AD + "<p>Job " + number + "</p>", NOW);
        return new PostingMessage(berlin.id(), berlin.companyId(), berlin.company(), berlin.title(), location, berlin.description(),
                berlin.contentHash(), berlin.url(), null, NOW, NOW, NOW, null);
    }
}
