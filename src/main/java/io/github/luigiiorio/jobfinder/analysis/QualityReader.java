package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Has Claude read the postings of the quality check with the model and the instructions the app uses today.
 * The answers go in their own table: the real postings do not change. If the instructions change, everything is read again.
 */
@Service
public class QualityReader {

    private static final Logger log = LoggerFactory.getLogger(QualityReader.class);

    /** One reading costs about 0.02 dollars. This is a long ad with a long answer, to stop before the maximum, not after. */
    static final BigDecimal AN_EXPENSIVE_READING = new BigDecimal("0.06");

    private final QualityPostingRepository qualityPostingRepository;
    private final QualityReadingRepository qualityReadingRepository;
    private final ClaudeClient claudeClient;
    private final DailyLimit dailyLimit;
    private final RoundLock roundLock;
    private final ClaudeModel model;
    private final String instructionsHash = instructionsHash();

    public QualityReader(QualityPostingRepository qualityPostingRepository, QualityReadingRepository qualityReadingRepository,
                         ClaudeClient claudeClient, DailyLimit dailyLimit, RoundLock roundLock,
                         @Value("${jobfinder.analysis.model}") String model) {
        this.qualityPostingRepository = qualityPostingRepository;
        this.qualityReadingRepository = qualityReadingRepository;
        this.claudeClient = claudeClient;
        this.dailyLimit = dailyLimit;
        this.roundLock = roundLock;
        this.model = ClaudeModel.withId(model);
    }

    /**
     * @param read    postings read, also in the rounds before this one
     * @param dollars what all of them cost
     * @param stopped why the round ended early, null if it did not
     */
    public record Result(int read, int postings, BigDecimal dollars, String stopped) {
    }

    /** The answers with the model and the instructions of today, by id of the quality posting. */
    public Map<Long, QualityReading> readings() {
        return qualityReadingRepository.findByModelAndInstructionsHash(model.id, instructionsHash).stream()
                .collect(Collectors.toMap(QualityReading::getQualityPostingId, Function.identity()));
    }

    /**
     * Reads the postings that are still missing: what was already read is not paid again.
     *
     * @param maxDollars    the most that all the readings together can cost, the ones already done included
     * @param limitOfTheDay in place of the daily limit, for this round only
     */
    public Result readMissing(BigDecimal maxDollars, int limitOfTheDay) {
        return roundLock.tryRun(() -> run(maxDollars, limitOfTheDay))
                .orElseGet(() -> new Result(0, 0, BigDecimal.ZERO, "another round is already running"));
    }

    private Result run(BigDecimal maxDollars, int limitOfTheDay) {
        List<QualityPosting> postings = qualityPostingRepository.findAllByOrderById();
        Map<Long, QualityReading> done = readings();
        BigDecimal spent = done.values().stream().map(QualityReading::getDollars).reduce(BigDecimal.ZERO, BigDecimal::add);
        int read = done.size();
        String stopped = null;
        for (QualityPosting posting : postings) {
            if (done.containsKey(posting.getId())) {
                continue;
            }
            if (dailyLimit.left(Instant.now(), limitOfTheDay) == 0) {
                stopped = "daily limit of " + limitOfTheDay + " reached";
                break;
            }
            if (spent.add(AN_EXPENSIVE_READING).compareTo(maxDollars) > 0) {
                stopped = "the next reading could go over " + maxDollars + " dollars";
                break;
            }
            JobText text = posting.text();
            ClaudeClient.Answer answer;
            try {
                answer = claudeClient.read(text, model);
            } catch (ClaudeUnavailableException e) {
                stopped = "Claude does not answer: " + e.getMessage();
                break;
            }
            dailyLimit.countPaidAnswer(Instant.now());
            QualityReading reading = qualityReadingRepository.save(toReading(posting, text, answer));
            spent = spent.add(reading.getDollars());
            read++;
            log.info("Quality check: {} of {} postings read, {} dollars", read, postings.size(), spent);
        }
        Result result = new Result(read, postings.size(), spent, stopped);
        log.info("Quality check, reading finished: {}", result);
        return result;
    }

    /** An answer that cannot be used is a result too: it is saved, and not asked again. */
    private QualityReading toReading(QualityPosting posting, JobText text, ClaudeClient.Answer answer) {
        Facts facts = null;
        String problem = answer.problem();
        if (problem == null) {
            try {
                facts = AnswerChecker.check(answer.facts(), text);
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            }
        }
        return new QualityReading(posting.getId(), model.id, instructionsHash, facts, problem,
                answer.usage().dollars(model), Instant.now());
    }

    private static String instructionsHash() {
        try {
            // Git can change the line endings from one computer to another: they are not a change of the instructions
            String text = new ClassPathResource("analysis-instructions.md").getContentAsString(StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in Java", e);
        }
    }
}
