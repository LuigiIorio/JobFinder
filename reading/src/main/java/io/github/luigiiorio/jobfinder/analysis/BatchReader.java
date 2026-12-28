package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Has Claude read many postings together, at half price: the batch leaves, and some minutes or hours later its answers are here.
 * One batch at a time. It is written down before it leaves, with the number Claude gives it, so after a restart (an update, a
 * crash) the reading collects the answers already paid and does not send another batch. Whoever calls it has the lock of the
 * paid rounds.
 */
@Service
class BatchReader {

    private static final Logger log = LoggerFactory.getLogger(BatchReader.class);

    /** If the number of a batch was lost, for this long we look for it at Claude. After that it surely never arrived. */
    private static final Duration LOST = Duration.ofMinutes(10);
    /** The clocks of the two sides are not the same. */
    private static final Duration CLOCKS = Duration.ofMinutes(1);
    /** The site gets the new jobs every this many answers, without waiting for the last one. */
    private static final int SEND_EVERY = 100;
    /** With fewer answers than this, the price of one ad and the wrong answers can be high by chance. */
    private static final int ENOUGH_TO_JUDGE = 20;
    /** With fewer postings, each one pays the instructions in full: it costs less. */
    private static final int WORTH_PREPARING = 5;
    /** Out of 100. More unusable answers than this mean a general problem. */
    private static final int TOO_MANY_FAILED = 10;

    private final ReadingBatchRepository batchRepository;
    private final ReadingBatchPostingRepository batchPostingRepository;
    private final ReadingBlockRepository blockRepository;
    private final ReadingBlockPostingRepository blockPostingRepository;
    private final ReadingRepository readingRepository;
    private final ReadingOutbox readingOutbox;
    private final AnalysisService analysisService;
    private final DailyLimit dailyLimit;
    private final ClaudeClient claudeClient;
    private final TransactionTemplate transactionTemplate;
    private final ClaudeModel model;
    private final BigDecimal maxDollarsPerAd;

    BatchReader(ReadingBatchRepository batchRepository, ReadingBatchPostingRepository batchPostingRepository,
                ReadingBlockRepository blockRepository, ReadingBlockPostingRepository blockPostingRepository,
                ReadingRepository readingRepository, ReadingOutbox readingOutbox, AnalysisService analysisService,
                DailyLimit dailyLimit, ClaudeClient claudeClient, TransactionTemplate transactionTemplate,
                @Value("${jobfinder.analysis.model}") String model,
                @Value("${jobfinder.analysis.batch.max-dollars-per-ad}") BigDecimal maxDollarsPerAd) {
        this.batchRepository = batchRepository;
        this.batchPostingRepository = batchPostingRepository;
        this.blockRepository = blockRepository;
        this.blockPostingRepository = blockPostingRepository;
        this.readingRepository = readingRepository;
        this.readingOutbox = readingOutbox;
        this.analysisService = analysisService;
        this.dailyLimit = dailyLimit;
        this.claudeClient = claudeClient;
        this.transactionTemplate = transactionTemplate;
        this.model = ClaudeModel.withId(model);
        this.maxDollarsPerAd = maxDollarsPerAd;
    }

    boolean isOut() {
        return batchRepository.existsByFinishedAtIsNull();
    }

    /** How many postings these dollars are enough for. Before it is read, each one counts as the most it should cost. */
    int roomFor(BigDecimal dollars) {
        return Math.max(0, dollars.divide(maxDollarsPerAd, 0, RoundingMode.DOWN).intValue());
    }

    /**
     * Sends the first of these postings that Claude really has to read. The ones that need no reading (closed, already read, or
     * with a text that was already read) are done at once, for free. If two have the same text only the first one leaves: the
     * other one copies its facts later.
     *
     * @param blockNumber null if they are not of a block
     * @param most        no more than this many leave
     * @return how many left. Zero: there was nothing to send, or no room
     * @throws ClaudeUnavailableException nothing left, and nothing was paid
     */
    int send(List<Long> postingIds, ReadingBatch.Purpose purpose, Integer blockNumber, int most) {
        Set<String> texts = new HashSet<>();
        Map<Long, Reading> toSend = new LinkedHashMap<>();
        for (Long id : postingIds) {
            Reading reading = readingRepository.findById(id).orElseThrow();
            if (!reading.isToRead(Instructions.HASH)) {
                done(blockNumber, id, reading.isOpen() && reading.getStatus() == AnalysisStatus.DONE ? Outcome.READ
                        : reading.isOpen() ? Outcome.FAILED : Outcome.GONE);
            } else if (analysisService.reuseFacts(reading)) {
                done(blockNumber, id, Outcome.READ);
            } else if (toSend.size() < most && texts.add(reading.getContentHash())) {
                toSend.put(id, reading);
            }
        }
        readingOutbox.sendNew(); // the copied facts
        if (!toSend.isEmpty()) {
            leave(toSend, purpose, blockNumber);
        }
        return toSend.size();
    }

    private void done(Integer blockNumber, Long postingId, Outcome outcome) {
        if (blockNumber != null) {
            transactionTemplate.executeWithoutResult(status ->
                    blockPostingRepository.findByBlockNumberAndJobPostingId(blockNumber, postingId).tried(outcome));
        }
    }

    private void leave(Map<Long, Reading> toSend, ReadingBatch.Purpose purpose, Integer blockNumber) {
        // Leaving the instructions at Claude costs as much as sending them with 3 or 4 ads. If it breaks, nothing left
        TokenUsage preparation = toSend.size() < WORTH_PREPARING ? TokenUsage.NONE : claudeClient.prepareBatch(model);
        Map<String, JobText> texts = new LinkedHashMap<>();
        // Written down before it leaves: if we stop now, the next check looks for it at Claude
        Long id = transactionTemplate.execute(status -> {
            ReadingBatch batch = batchRepository.saveAndFlush(new ReadingBatch(purpose, blockNumber, Instant.now()));
            pay(batch, preparation, preparation.dollarsWithLongMemory(model));
            toSend.values().forEach(reading ->
                    texts.put(batchPostingRepository.save(new ReadingBatchPosting(batch.getId(), reading)).customId(), JobText.of(reading)));
            return batch.getId();
        });
        String claudeId;
        try {
            claudeId = claudeClient.sendBatch(texts, model);
        } catch (ClaudeUnavailableException e) {
            if (e.maybeArrived()) {
                log.warn("Batch {}: nobody knows if Claude got it ({}). The next checks look for it", id, e.getMessage());
                return;
            }
            finish(id, "Claude did not take it: " + e.getMessage());
            throw e;
        }
        arrived(id, claudeId);
        log.info("Batch {}: {} ads left ({}), Claude calls it {}", id, texts.size(), purpose, claudeId);
    }

    private void arrived(Long id, String claudeId) {
        transactionTemplate.executeWithoutResult(status -> batchRepository.findById(id).orElseThrow().arrived(claudeId));
    }

    /**
     * Collects the answers of the batch that is out, if they are ready.
     *
     * @return true when no batch is out any more
     */
    boolean collect() {
        ReadingBatch batch = batchRepository.findByFinishedAtIsNull().orElse(null);
        if (batch == null) {
            return true;
        }
        List<ReadingBatchPosting> sent = batchPostingRepository.findByBatchIdOrderById(batch.getId());
        String claudeId = batch.getClaudeId();
        if (claudeId == null) {
            Optional<String> found = claudeClient.findBatch(batch.getStartedAt().minus(CLOCKS), sent.size(), batchRepository::existsByClaudeId);
            if (found.isEmpty()) {
                if (batch.getStartedAt().plus(LOST).isAfter(Instant.now())) {
                    return false;
                }
                finish(batch.getId(), "it never arrived at Claude");
                return true;
            }
            claudeId = found.get();
            arrived(batch.getId(), claudeId);
            log.info("Batch {}: it had arrived, Claude calls it {}", batch.getId(), claudeId);
        }
        if (!claudeClient.isBatchReady(claudeId)) {
            return false;
        }
        Map<String, ReadingBatchPosting> toSave = new HashMap<>();
        sent.stream().filter(posting -> posting.getOutcome() == null).forEach(posting -> toSave.put(posting.customId(), posting));
        claudeClient.batchAnswers(claudeId, answer -> {
            ReadingBatchPosting posting = toSave.remove(answer.id());
            if (posting == null) {
                return; // saved before a restart
            }
            if (answer.answer() == null) {
                log.warn("Batch {}: posting {} was not read: {}", batch.getId(), posting.getPostingId(), answer.notRead());
                transactionTemplate.executeWithoutResult(status ->
                        batchPostingRepository.findById(posting.getId()).orElseThrow().ended(ReadingBatchPosting.Outcome.NO_ANSWER));
                return;
            }
            save(batch, posting, answer.answer());
            if (toSave.size() % SEND_EVERY == 0) {
                readingOutbox.sendNew();
            }
        });
        finish(batch.getId(), null);
        return true;
    }

    /** The facts, the cost and the end of this posting are saved together: a restart cannot leave one without the others. */
    private void save(ReadingBatch batch, ReadingBatchPosting posting, ClaudeClient.Answer answer) {
        try {
            transactionTemplate.executeWithoutResult(status -> save(batch, posting.getId(), answer, answer.problem()));
        } catch (RuntimeException e) {
            log.warn("Batch {}: the facts of posting {} cannot be saved", batch.getId(), posting.getPostingId(), e);
            transactionTemplate.executeWithoutResult(status -> save(batch, posting.getId(), answer, "facts not saved: " + e));
        }
    }

    private void save(ReadingBatch batch, Long postingId, ClaudeClient.Answer answer, String problemOfTheAnswer) {
        ReadingBatchPosting posting = batchPostingRepository.findById(postingId).orElseThrow();
        Reading reading = readingRepository.findToChange(posting.getPostingId()).orElseThrow();
        pay(batchRepository.findById(batch.getId()).orElseThrow(), answer.usage(), answer.usage().dollarsInBatch(model));
        if (batch.getPurpose() == ReadingBatch.Purpose.NEW) {
            dailyLimit.countPaidAnswer(Instant.now());
        }
        if (batch.getBlockNumber() != null) {
            blockRepository.findById(batch.getBlockNumber()).orElseThrow().answered();
        }
        if (!reading.getContentHash().equals(posting.getContentHash())) {
            // The answer is about a text that is not there any more: the new one is already among the postings to read
            posting.ended(ReadingBatchPosting.Outcome.CHANGED);
            return;
        }
        String problem = problemOfTheAnswer;
        if (problem == null) {
            try {
                Facts facts = AnswerChecker.check(answer.facts(), JobText.of(reading));
                reading.done(posting.getContentHash(), facts, model.id, Instructions.HASH, Instant.now());
                AnalysisService.logIfOutside(reading, facts);
                ended(batch, posting, ReadingBatchPosting.Outcome.READ, Outcome.READ);
                return;
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
            }
        }
        log.warn("Batch {}: the answer about posting {} cannot be used: {}", batch.getId(), posting.getPostingId(), problem);
        boolean waiting = reading.getStatus() == AnalysisStatus.WAITING; // otherwise it was read again, and the old facts stay
        if (waiting) {
            reading.failed(posting.getContentHash(), problem, AnalysisService.MAX_ATTEMPTS);
        }
        boolean oneMoreTry = waiting && reading.getStatus() == AnalysisStatus.WAITING;
        ended(batch, posting, ReadingBatchPosting.Outcome.FAILED, oneMoreTry ? null : Outcome.FAILED);
    }

    /** @param inTheBlock null: it is still to read */
    private void ended(ReadingBatch batch, ReadingBatchPosting posting, ReadingBatchPosting.Outcome outcome, Outcome inTheBlock) {
        posting.ended(outcome);
        if (batch.getBlockNumber() != null && inTheBlock != null) {
            blockPostingRepository.findByBlockNumberAndJobPostingId(batch.getBlockNumber(), posting.getPostingId()).tried(inTheBlock);
        }
    }

    /** Inside a transaction. */
    private void pay(ReadingBatch batch, TokenUsage usage, BigDecimal dollars) {
        batch.paid(usage, dollars);
        if (batch.getBlockNumber() != null) {
            blockRepository.findById(batch.getBlockNumber()).orElseThrow().spent(dollars);
        }
    }

    /** The postings without an answer go back among the ones to read. If something looks wrong, the block does not go on by itself. */
    private void finish(Long id, String whyItDidNotLeave) {
        transactionTemplate.executeWithoutResult(status -> {
            List<ReadingBatchPosting> postings = batchPostingRepository.findByBatchIdOrderById(id);
            postings.stream().filter(posting -> posting.getOutcome() == null).forEach(posting -> posting.ended(ReadingBatchPosting.Outcome.NO_ANSWER));
            ReadingBatch batch = batchRepository.findById(id).orElseThrow();
            String problem = whyItDidNotLeave != null ? whyItDidNotLeave : whatIsWrong(batch, postings);
            batch.finished(problem, Instant.now());
            if (problem != null && whyItDidNotLeave == null && batch.getBlockNumber() != null) {
                blockRepository.findById(batch.getBlockNumber()).orElseThrow().stopped(problem);
            }
            TokenUsage usage = batch.usage();
            log.info("Batch {} finished: {} read, {} unusable answers, {} changed in the meantime, {} without an answer, {} dollars ({}). Problem: {}", id,
                    count(postings, ReadingBatchPosting.Outcome.READ), count(postings, ReadingBatchPosting.Outcome.FAILED),
                    count(postings, ReadingBatchPosting.Outcome.CHANGED), count(postings, ReadingBatchPosting.Outcome.NO_ANSWER),
                    batch.getDollars(), usage, problem);
        });
        readingOutbox.sendNew();
    }

    private String whatIsWrong(ReadingBatch batch, List<ReadingBatchPosting> postings) {
        int failed = count(postings, ReadingBatchPosting.Outcome.FAILED);
        int answers = postings.size() - count(postings, ReadingBatchPosting.Outcome.NO_ANSWER);
        if (answers == 0) {
            return "Claude read none of the " + postings.size() + " ads of the batch";
        }
        if (answers < ENOUGH_TO_JUDGE) {
            return null;
        }
        if (failed * 100 > answers * TOO_MANY_FAILED) {
            return failed + " answers of " + answers + " cannot be used";
        }
        return batch.getDollars().compareTo(maxDollarsPerAd.multiply(BigDecimal.valueOf(answers))) <= 0 ? null
                : "an ad costs more than " + maxDollarsPerAd.stripTrailingZeros().toPlainString() + " dollars: " + answers + " ads cost "
                        + batch.getDollars().setScale(2, RoundingMode.HALF_UP);
    }

    static int count(List<ReadingBatchPosting> postings, ReadingBatchPosting.Outcome outcome) {
        return (int) postings.stream().filter(posting -> posting.getOutcome() == outcome).count();
    }
}
