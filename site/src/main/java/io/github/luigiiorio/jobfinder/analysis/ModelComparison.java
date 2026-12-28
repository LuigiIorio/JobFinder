package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import io.swagger.v3.oas.annotations.media.Schema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Has the models read the postings of the quality check, to choose the one to use. The answers go in their own table:
 * the real postings do not change. Every model gets one attempt, so unusable answers are part of the result.
 */
@Service
public class ModelComparison {

    private static final Logger log = LoggerFactory.getLogger(ModelComparison.class);

    private final QualityPostingRepository qualityPostingRepository;
    private final ModelReadingRepository modelReadingRepository;
    private final ClaudeClient claudeClient;
    private final DailyLimit dailyLimit;
    private final RoundLock roundLock;
    private final Executor threads = task -> Thread.ofVirtual().name("comparison").start(task);

    public ModelComparison(QualityPostingRepository qualityPostingRepository,
                           ModelReadingRepository modelReadingRepository, ClaudeClient claudeClient,
                           DailyLimit dailyLimit, RoundLock roundLock) {
        this.qualityPostingRepository = qualityPostingRepository;
        this.modelReadingRepository = modelReadingRepository;
        this.claudeClient = claudeClient;
        this.dailyLimit = dailyLimit;
        this.roundLock = roundLock;
    }

    /** What one model did in this comparison. */
    public record ModelResult(
            @Schema(description = "Ads read, and paid") int read,
            @Schema(description = "Among them, the answers that cannot be used") int unusable,
            @Schema(description = "Claude did not answer") int noAnswer,
            BigDecimal dollars) {

        static final ModelResult NONE = new ModelResult(0, 0, 0, BigDecimal.ZERO);

        ModelResult plus(ModelResult other) {
            return new ModelResult(read + other.read, unusable + other.unusable, noAnswer + other.noAnswer,
                    dollars.add(other.dollars));
        }
    }

    @Schema(name = "ComparisonResult")
    public record Result(
            @Schema(description = "Ads done by every model", example = "30") int postings,
            @Schema(description = "What each model did, and what it cost", example = """
                    {"SONNET": {"read": 30, "unusable": 0, "noAnswer": 0, "dollars": 0.332000},
                     "OPUS": {"read": 30, "unusable": 0, "noAnswer": 0, "dollars": 0.491000}}""")
            Map<ClaudeModel, ModelResult> models,
            @Schema(description = "Why the comparison ended early. Null if it did not", types = {"string", "null"}, example = "null")
            String stopped) {
    }

    /** Answers already saved are not paid again. */
    public Result compare(Set<ClaudeModel> models) {
        return roundLock.tryRun(() -> run(qualityPostingRepository.findAllByOrderById(), models))
                .orElseGet(() -> new Result(0, Map.of(), "another round is already running"));
    }

    private Result run(List<QualityPosting> postings, Set<ClaudeModel> models) {
        Map<ClaudeModel, ModelResult> results = new EnumMap<>(ClaudeModel.class);
        String stopped = null;
        int done = 0;
        for (QualityPosting posting : postings) {
            List<ClaudeModel> missing = models.stream()
                    .filter(model -> !modelReadingRepository.existsByJobPostingIdAndModelAndContentHash(
                            posting.getJobPostingId(), model.id, posting.getContentHash()))
                    .toList();
            if (dailyLimit.left(Instant.now()) < missing.size()) {
                stopped = "daily limit of " + dailyLimit.value() + " reached";
                break;
            }
            Map<ClaudeModel, ModelResult> answers = read(posting, missing);
            answers.forEach((model, result) -> results.merge(model, result, ModelResult::plus));
            if (!missing.isEmpty() && answers.values().stream().allMatch(result -> result.noAnswer() > 0)) {
                stopped = "Claude does not answer";
                break;
            }
            done++;
            log.info("Comparison: posting {} of {} done", done, postings.size());
        }
        Result result = new Result(done, results, stopped);
        log.info("Comparison finished: {}", result);
        return result;
    }

    /** The models read at the same time, but their answers are counted and saved one by one. */
    private Map<ClaudeModel, ModelResult> read(QualityPosting posting, List<ClaudeModel> models) {
        JobText text = posting.text();
        Map<ClaudeModel, CompletableFuture<ClaudeClient.Answer>> answers = new EnumMap<>(ClaudeModel.class);
        for (ClaudeModel model : models) {
            answers.put(model, CompletableFuture.supplyAsync(() -> claudeClient.read(text, model), threads));
        }
        Map<ClaudeModel, ModelResult> results = new EnumMap<>(ClaudeModel.class);
        answers.forEach((model, answer) -> results.put(model, save(posting, text, model, answer)));
        return results;
    }

    private ModelResult save(QualityPosting posting, JobText text, ClaudeModel model,
                             CompletableFuture<ClaudeClient.Answer> future) {
        ClaudeClient.Answer answer;
        try {
            answer = future.join();
        } catch (CompletionException e) {
            log.warn("Comparison: no answer from {} on posting {}: {}", model.id, posting.getJobPostingId(), e.getMessage());
            return new ModelResult(0, 0, 1, BigDecimal.ZERO);
        }
        dailyLimit.countPaidAnswer(Instant.now());
        Facts facts = null;
        String problem = answer.problem();
        if (problem == null) {
            try {
                facts = AnswerChecker.check(answer.facts(), text);
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            }
        }
        ModelReading reading = modelReadingRepository.save(new ModelReading(posting.getJobPostingId(),
                posting.getContentHash(), model, facts, problem, answer.usage(), Instant.now()));
        return new ModelResult(1, problem == null ? 0 : 1, 0, reading.getDollars());
    }
}
