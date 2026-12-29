package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reads again, in one batch, the open postings that were read with older instructions. Only by command. Until the new answer is
 * good, the site shows the old one. What was read again is not paid twice: the same command goes on with what is left.
 * It also gives one more try to the postings that failed, after a mistake of ours was corrected.
 */
@Service
public class ReadAgain {

    private final ReadingRepository readingRepository;
    private final ReadingBatchRepository batchRepository;
    private final ReadingBatchPostingRepository batchPostingRepository;
    private final ReadingBlockRepository blockRepository;
    private final BatchReader batchReader;
    private final RoundLock roundLock;
    private final TransactionTemplate transactionTemplate;
    private final BigDecimal maxDollars;
    private final BigDecimal maxDollarsForFailed;
    private final ClaudeModel model;

    ReadAgain(ReadingRepository readingRepository, ReadingBatchRepository batchRepository, ReadingBatchPostingRepository batchPostingRepository,
              ReadingBlockRepository blockRepository, BatchReader batchReader, RoundLock roundLock,
              TransactionTemplate transactionTemplate, @Value("${jobfinder.analysis.again.max-dollars}") BigDecimal maxDollars,
              @Value("${jobfinder.analysis.again.failed-max-dollars}") BigDecimal maxDollarsForFailed,
              @Value("${jobfinder.analysis.model}") String model) {
        this.readingRepository = readingRepository;
        this.batchRepository = batchRepository;
        this.batchPostingRepository = batchPostingRepository;
        this.blockRepository = blockRepository;
        this.batchReader = batchReader;
        this.roundLock = roundLock;
        this.transactionTemplate = transactionTemplate;
        this.maxDollars = maxDollars;
        this.maxDollarsForFailed = maxDollarsForFailed;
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
        return status(false);
    }

    /** @param onlyDoubtful counts only the ads whose old answer is probably wrong: see isDoubtful */
    public Status status(boolean onlyDoubtful) {
        int toRead = toRead(onlyDoubtful).size();
        boolean running = batchRepository.findByFinishedAtIsNull().filter(batch -> batch.getPurpose() == ReadingBatch.Purpose.AGAIN).isPresent();
        AnalysisSummary last = batchRepository.findFirstByPurposeAndFinishedAtIsNotNullOrderByIdDesc(ReadingBatch.Purpose.AGAIN)
                .map(this::summary).orElse(null);
        return new Status(running, toRead, BlockReader.expected(toRead), maxDollars, last);
    }

    /** It answers when the batch has left. */
    public Status start(boolean onlyDoubtful) {
        if (toRead(onlyDoubtful).isEmpty()) {
            throw new BlockRefused("No ad to read again: all of them were read with the instructions of today");
        }
        send(() -> batchReader.send(toRead(onlyDoubtful), ReadingBatch.Purpose.AGAIN, null, batchReader.roomFor(maxDollars)));
        return status(onlyDoubtful);
    }

    /** @param error why the last attempt failed */
    public record Failed(Long postingId, String company, String title, String error) {
    }

    /** The open postings that the app stopped trying to read. */
    public List<Failed> failed() {
        return readingRepository.findOpenAndFailed().stream()
                .map(reading -> new Failed(reading.getPostingId(), reading.getCompany(), reading.getTitle(), reading.getError())).toList();
    }

    /**
     * One more try, and only one, for the postings that failed. It answers when the batch has left. If Claude does not take it they
     * are among the ones to read, so the automatic reading tries again.
     */
    public Status startFailed() {
        if (failed().isEmpty()) {
            throw new BlockRefused("No ad failed");
        }
        send(() -> {
            int room = batchReader.roomFor(maxDollarsForFailed);
            List<Long> ids = readingRepository.findOpenAndFailed().stream().map(Reading::getPostingId).limit(room).toList();
            transactionTemplate.executeWithoutResult(status -> ids.forEach(id -> readingRepository.findToChange(id)
                    .filter(reading -> reading.getStatus() == AnalysisStatus.FAILED)
                    .ifPresent(reading -> reading.oneMoreTry(AnalysisService.MAX_ATTEMPTS))));
            return batchReader.send(ids, ReadingBatch.Purpose.AGAIN, null, room);
        });
        return status();
    }

    private void send(Supplier<Integer> batch) {
        roundLock.tryRun(() -> {
            if (batchReader.isOut() || blockRepository.findFirstByFinishedAtIsNullAndStoppedIsNullOrderByNumber().isPresent()) {
                throw BlockReader.alreadyReading();
            }
            try {
                return batch.get();
            } catch (ClaudeUnavailableException e) {
                throw new BlockRefused("Claude did not take the ads: " + e.getMessage());
            }
        }).orElseThrow(BlockReader::alreadyReading);
    }

    private List<Long> toRead(boolean onlyDoubtful) {
        return readingRepository.findOldReadings(Instructions.HASH).stream()
                .filter(ad -> !onlyDoubtful || isDoubtful(ad)).map(ReadingRepository.OldReading::postingId).toList();
    }

    /** Where the older instructions were wrong most often: the job page and the text do not agree on the work mode, or an architect. */
    private static boolean isDoubtful(ReadingRepository.OldReading ad) {
        WorkMode found = ad.facts() == null ? null : ad.facts().workMode();
        return found != null && ad.boardWorkMode() != null && found != ad.boardWorkMode()
                || ad.title().toLowerCase(Locale.ROOT).contains("architect");
    }

    private AnalysisSummary summary(ReadingBatch batch) {
        List<ReadingBatchPosting> postings = batchPostingRepository.findByBatchIdOrderById(batch.getId());
        return new AnalysisSummary(model.id, BatchReader.count(postings, ReadingBatchPosting.Outcome.READ), 0,
                BatchReader.count(postings, ReadingBatchPosting.Outcome.FAILED), BatchReader.count(postings, ReadingBatchPosting.Outcome.NO_ANSWER),
                batch.getProblem(), batch.usage(), batch.getDollars());
    }
}
