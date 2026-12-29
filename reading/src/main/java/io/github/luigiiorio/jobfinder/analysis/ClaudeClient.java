package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Usage;
import com.anthropic.models.messages.batches.BatchCreateParams;
import com.anthropic.models.messages.batches.BatchListParams;
import com.anthropic.models.messages.batches.MessageBatch;
import com.anthropic.models.messages.batches.MessageBatchIndividualResponse;
import com.anthropic.models.messages.batches.MessageBatchResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Sends postings to Claude and gets their facts back: one at a time, or many in a batch, at half price and with the answers later. */
@Component
public class ClaudeClient {

    /** A normal answer is about 500 tokens. A longer one is cut, and cannot be used: this is what limits the cost of one reading. */
    private static final long MAX_TOKENS = 6_000;
    /** Sending 2,000 postings is about 30 MB. */
    private static final Duration TIME_TO_SEND = Duration.ofMinutes(5);

    private AnthropicClient client;

    @Autowired
    ClaudeClient() {
        // The real client is created at the first call, so the app starts even without a key
    }

    ClaudeClient(AnthropicClient client) {
        this.client = client;
    }

    /** problem is null when the answer can be used. An answer is paid for even when it cannot be used. */
    record Answer(PostingAnswer facts, String problem, TokenUsage usage) {
    }

    /**
     * What happened to one posting of a batch.
     *
     * @param id      the one it was sent with
     * @param answer  null if Claude did not read it: then nothing was paid
     * @param notRead why, null if there is an answer
     */
    record BatchAnswer(String id, Answer answer, String notRead) {
    }

    Answer read(JobText text, ClaudeModel model) {
        try {
            return toAnswer(client().messages().create(request(text, model, MAX_TOKENS, CacheControlEphemeral.Ttl.TTL_5M)));
        } catch (AnthropicInvalidDataException e) {
            return new Answer(null, "unreadable answer: " + e.getMessage(), TokenUsage.NONE);
        } catch (AnthropicException e) {
            // The client already tried again on its own when it made sense (2 more times)
            throw new ClaudeUnavailableException(e);
        }
    }

    /**
     * Leaves the instructions in the memory of Claude for one hour, so the postings of a batch, read all together, pay a twentieth
     * for them. Its answer is one word and is thrown away. It is also the proof that the key, the credit and the form are fine.
     *
     * @return what it cost, at the full price
     */
    TokenUsage prepareBatch(ClaudeModel model) {
        try {
            return toUsage(client().messages().create(request(new JobText("-", "-", "-"), model, 1, CacheControlEphemeral.Ttl.TTL_1H).rawParams()).usage());
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
    }

    /**
     * Sends the postings all together.
     *
     * @param texts by id: up to 64 letters, numbers and dashes
     * @return the number Claude gave to the batch
     * @throws ClaudeUnavailableException it can have arrived all the same: findBatch says it
     */
    String sendBatch(Map<String, JobText> texts, ClaudeModel model) {
        BatchCreateParams.Builder batch = BatchCreateParams.builder();
        texts.forEach((id, text) -> batch.addRequest(BatchCreateParams.Request.builder().customId(id).params(inBatch(text, model)).build()));
        try {
            // On its own the client would send it again after a lost answer: two batches, paid twice
            return client().withOptions(options -> options.maxRetries(0).timeout(TIME_TO_SEND)).messages().batches().create(batch.build()).id();
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
    }

    /**
     * Looks for a batch whose number was lost.
     *
     * @param from  it was sent after this moment
     * @param size  how many postings it has
     * @param known the batches that are certainly another one
     */
    Optional<String> findBatch(Instant from, int size, Predicate<String> known) {
        try {
            // The newest first
            for (MessageBatch batch : client().messages().batches().list(BatchListParams.builder().limit(100).build()).items()) {
                var counts = batch.requestCounts();
                long postings = counts.processing() + counts.succeeded() + counts.errored() + counts.canceled() + counts.expired();
                if (postings == size && !batch.createdAt().isBefore(from.atOffset(ZoneOffset.UTC)) && !known.test(batch.id())) {
                    return Optional.of(batch.id());
                }
            }
            return Optional.empty();
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
    }

    /** Are all the answers ready? It takes less than an hour most of the times, 24 at most. */
    boolean isBatchReady(String batch) {
        try {
            return client().messages().batches().retrieve(batch).processingStatus().equals(MessageBatch.ProcessingStatus.ENDED);
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
    }

    /** All the answers of a batch that is ready, in any order. They can be asked again for 29 days, for free. */
    void batchAnswers(String batch, Consumer<BatchAnswer> consumer) {
        try (StreamResponse<MessageBatchIndividualResponse> answers = client().messages().batches().resultsStreaming(batch)) {
            answers.stream().map(ClaudeClient::toBatchAnswer).forEach(consumer);
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
    }

    private static BatchAnswer toBatchAnswer(MessageBatchIndividualResponse response) {
        MessageBatchResult result = response.result();
        if (result.isSucceeded()) {
            return new BatchAnswer(response.customId(), toAnswer(new StructuredMessage<>(PostingAnswer.class, result.asSucceeded().message())), null);
        }
        return new BatchAnswer(response.customId(), null,
                result.isErrored() ? "error: " + result.asErrored().error().error() : result.isExpired() ? "expired" : "not read");
    }

    private static ClaudeUnavailableException unavailable(AnthropicException e) {
        if (e instanceof AnthropicServiceException answer) {
            boolean broke = answer.statusCode() >= 500 && answer.statusCode() != 529; // 529: too busy, it refused it
            return new ClaudeUnavailableException(e, broke, answer.statusCode() >= 500 || answer.statusCode() == 429 || answer.statusCode() == 408);
        }
        // Without a key the request does not even leave. An answer that cannot be read is an answer: Claude got the request
        boolean left = e instanceof AnthropicIoException || e instanceof AnthropicInvalidDataException;
        return new ClaudeUnavailableException(e, left, left);
    }

    /** The same request as for one posting, in the form that a batch wants. */
    private static BatchCreateParams.Request.Params inBatch(JobText text, ClaudeModel model) {
        MessageCreateParams one = request(text, model, MAX_TOKENS, CacheControlEphemeral.Ttl.TTL_1H).rawParams();
        return BatchCreateParams.Request.Params.builder()
                .model(one.model()).maxTokens(one.maxTokens()).messages(one.messages())
                .systemOfTextBlockParams(one.system().orElseThrow().asTextBlockParams())
                .outputConfig(one.outputConfig().orElseThrow())
                .build();
    }

    /** @param memory how long Claude remembers the instructions, the same for every posting: read from its memory they cost less */
    private static StructuredMessageCreateParams<PostingAnswer> request(JobText text, ClaudeModel model, long maxTokens, CacheControlEphemeral.Ttl memory) {
        return MessageCreateParams.builder()
                .model(model.id)
                .maxTokens(maxTokens)
                .systemOfTextBlockParams(List.of(TextBlockParam.builder()
                        .text(Instructions.TEXT)
                        .cacheControl(CacheControlEphemeral.builder().ttl(memory).build())
                        .build()))
                .outputConfig(PostingAnswer.class)
                .addUserMessage("""
                        <title>%s</title>
                        <location>%s</location>%s
                        <text>
                        %s
                        </text>""".formatted(text.title(), text.location(),
                        text.workMode() == null ? "" : "\n<work_mode>" + text.workModeInWords() + "</work_mode>", text.description()))
                .build();
    }

    private static Answer toAnswer(StructuredMessage<PostingAnswer> message) {
        TokenUsage usage = toUsage(message.usage());
        StopReason stopReason = message.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(stopReason)) {
            return new Answer(null, "incomplete answer: " + stopReason, usage);
        }
        try {
            return message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .reduce((first, last) -> last)
                    .map(block -> new Answer(block.text(), null, usage))
                    .orElseGet(() -> new Answer(null, "empty answer", usage));
        } catch (AnthropicInvalidDataException e) {
            return new Answer(null, "unreadable answer: " + e.getMessage(), usage);
        }
    }

    private static TokenUsage toUsage(Usage usage) {
        return new TokenUsage(usage.inputTokens(), usage.cacheCreationInputTokens().orElse(0L),
                usage.cacheReadInputTokens().orElse(0L), usage.outputTokens());
    }

    /** Uses the key in the environment variable ANTHROPIC_API_KEY. It is never written in the code or in the config. */
    private synchronized AnthropicClient client() {
        if (client == null) {
            client = AnthropicOkHttpClient.builder().fromEnv().timeout(Duration.ofMinutes(3)).build();
        }
        return client;
    }
}
