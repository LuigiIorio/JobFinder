package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Reads again, in one batch, the open postings that were read with older instructions. Only by command. Until the new answer is
 * good, the site shows the old one. What was read again is not paid twice: the same command goes on with what is left.
 */
@Service
public class ReadAgain {

    private final ReadingRepository readingRepository;
    private final ReadingBatchRepository batchRepository;
    private final ReadingBatchPostingRepository batchPostingRepository;
    private final ReadingBlockRepository blockRepository;
    private final BatchReader batchReader;
    private final RoundLock roundLock;
    private final BigDecimal maxDollars;
    private final ClaudeModel model;

    ReadAgain(ReadingRepository readingRepository, ReadingBatchRepository batchRepository, ReadingBatchPostingRepository batchPostingRepository,
              ReadingBlockRepository blockRepository, BatchReader batchReader, RoundLock roundLock,
              @Value("${jobfinder.analysis.again.max-dollars}") BigDecimal maxDollars, @Value("${jobfinder.analysis.model}") String model) {
        this.readingRepository = readingRepository;
        this.batchRepository = batchRepository;
        this.batchPostingRepository = batchPostingRepository;
        this.blockRepository = blockRepository;
        this.batchReader = batchReader;
        this.roundLock = roundLock;
        this.maxDollars = maxDollars;
        this.model = ClaudeModel.withId(model);
    }

    /**
     * @param toRead          how many postings were read with older instructions
     * @param expectedDollars what they should cost
     * @param maxDollars      one command sends no more postings than these dollars are enough for
     * @param last            how the last command ended, null if there was none
     */
    public record Status(boolean running, int toRead, BigDecimal expectedDollars, BigDecimal maxDollars, AnalysisSummary last) {
    }

    public Status status() {
        int toRead = toRead().size();
        boolean running = batchRepository.findByFinishedAtIsNull().filter(batch -> batch.getPurpose() == ReadingBatch.Purpose.AGAIN).isPresent();
        AnalysisSummary last = batchRepository.findFirstByPurposeAndFinishedAtIsNotNullOrderByIdDesc(ReadingBatch.Purpose.AGAIN)
                .map(this::summary).orElse(null);
        return new Status(running, toRead, BlockReader.expected(toRead), maxDollars, last);
    }

    /** It answers when the batch has left. */
    public Status start() {
        if (toRead().isEmpty()) {
            throw new BlockRefused("No ad to read again: all of them were read with the instructions of today");
        }
        roundLock.tryRun(() -> {
            if (batchReader.isOut() || blockRepository.findFirstByFinishedAtIsNullAndStoppedIsNullOrderByNumber().isPresent()) {
                throw BlockReader.alreadyReading();
            }
            try {
                return batchReader.send(toRead(), ReadingBatch.Purpose.AGAIN, null, batchReader.roomFor(maxDollars));
            } catch (ClaudeUnavailableException e) {
                throw new BlockRefused("Claude did not take the ads: " + e.getMessage());
            }
        }).orElseThrow(BlockReader::alreadyReading);
        return status();
    }

    private List<Long> toRead() {
        return readingRepository.findReadWithOtherInstructions(Instructions.HASH);
    }

    private AnalysisSummary summary(ReadingBatch batch) {
        List<ReadingBatchPosting> postings = batchPostingRepository.findByBatchIdOrderById(batch.getId());
        return new AnalysisSummary(model.id, BatchReader.count(postings, ReadingBatchPosting.Outcome.READ), 0,
                BatchReader.count(postings, ReadingBatchPosting.Outcome.FAILED), BatchReader.count(postings, ReadingBatchPosting.Outcome.NO_ANSWER),
                batch.getProblem(), batch.usage(), batch.getDollars());
    }
}
