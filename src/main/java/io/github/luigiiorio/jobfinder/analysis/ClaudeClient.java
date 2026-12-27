package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Usage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Sends one posting to Claude and gets its facts back. */
@Component
public class ClaudeClient {

    /** If it changes, the prices in TokenUsage change too. */
    static final String MODEL = "claude-opus-5-6";

    private final String instructions = readInstructions();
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

    Answer read(JobText text) {
        try {
            return toAnswer(client().messages().create(request(text)));
        } catch (AnthropicInvalidDataException e) {
            return new Answer(null, "unreadable answer: " + e.getMessage(), TokenUsage.NONE);
        } catch (AnthropicException e) {
            // The client already tried again on its own when it made sense (2 more times)
            throw new ClaudeUnavailableException(e);
        }
    }

    private StructuredMessageCreateParams<PostingAnswer> request(JobText text) {
        return MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(16_000L)
                .systemOfTextBlockParams(List.of(TextBlockParam.builder()
                        .text(instructions)
                        .cacheControl(CacheControlEphemeral.builder().build()) // the same for every posting: cheaper
                        .build()))
                .outputConfig(PostingAnswer.class)
                .addUserMessage("""
                        <title>%s</title>
                        <location>%s</location>
                        <text>
                        %s
                        </text>""".formatted(text.title(), text.location(), text.description()))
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

    private static String readInstructions() {
        try {
            return new ClassPathResource("analysis-instructions.md").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
