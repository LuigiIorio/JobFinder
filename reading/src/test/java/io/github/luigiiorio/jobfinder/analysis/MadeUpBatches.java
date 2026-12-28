package io.github.luigiiorio.jobfinder.analysis;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** The batches of a made-up Claude: it keeps what it gets, and answers when the test says so. */
final class MadeUpBatches {

    /** In a batch, with Opus, it costs 0.0111 dollars. */
    static final TokenUsage USAGE = new TokenUsage(3000, 0, 1000, 500);

    /** What Claude got, one entry for each batch: the ads by id. */
    final List<Map<String, JobText>> got = new ArrayList<>();
    boolean ready = true;
    /** Null: Claude did not read this ad. */
    Function<JobText, ClaudeClient.Answer> answers = text -> new ClaudeClient.Answer(TestAnswers.good(), null, USAGE);
    /** Thrown after Claude got the batch, or before it did. */
    ClaudeUnavailableException lost;
    ClaudeUnavailableException refused;

    MadeUpBatches(ClaudeClient claude) {
        when(claude.prepareBatch(any())).thenReturn(TokenUsage.NONE);
        when(claude.sendBatch(any(), any())).thenAnswer(call -> {
            if (refused != null) {
                throw refused;
            }
            got.add(Map.copyOf(call.<Map<String, JobText>>getArgument(0)));
            if (lost != null) {
                throw lost;
            }
            return "msgbatch_" + got.size();
        });
        when(claude.findBatch(any(), anyInt(), any())).thenAnswer(call -> {
            Predicate<String> known = call.getArgument(2);
            return got.isEmpty() || got.getLast().size() != call.<Integer>getArgument(1) || known.test("msgbatch_" + got.size())
                    ? Optional.empty() : Optional.of("msgbatch_" + got.size());
        });
        when(claude.isBatchReady(anyString())).thenAnswer(call -> ready);
        doAnswer(call -> {
            Consumer<ClaudeClient.BatchAnswer> consumer = call.getArgument(1);
            got.get(Integer.parseInt(call.<String>getArgument(0).substring("msgbatch_".length())) - 1).forEach((id, text) -> {
                ClaudeClient.Answer answer = answers.apply(text);
                consumer.accept(new ClaudeClient.BatchAnswer(id, answer, answer == null ? "expired" : null));
            });
            return null;
        }).when(claude).batchAnswers(anyString(), any());
    }

    int adsSent() {
        return got.stream().mapToInt(Map::size).sum();
    }
}
