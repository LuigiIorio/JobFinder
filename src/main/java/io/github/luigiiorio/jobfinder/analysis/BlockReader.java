package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

import io.github.luigiiorio.jobfinder.analysis.Allowance.Outcome;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;

/**
 * Reads the old postings in blocks: 50, 100, 200, then all the others. A block starts only by command, and only after the
 * previous one was read, checked by another model and approved. It does not count for the daily limit, because it has two
 * limits of its own: a fixed list of postings, each one tried once, and a maximum in dollars.
 */
@Service
public class BlockReader {

    private static final Logger log = LoggerFactory.getLogger(BlockReader.class);

    /** What one posting cost in the trial on 100 real ones (27 December 2026). */
    static final BigDecimal A_READING = new BigDecimal("0.019");
    private static final String ALL = "all";

    private final ReadingBlockRepository blockRepository;
    private final ReadingBlockPostingRepository blockPostingRepository;
    private final JobPostingRepository jobPostingRepository;
    private final AnalysisService analysisService;
    private final RoundLock roundLock;
    private final TransactionTemplate transactionTemplate;
    private final ClaudeModel model;
    private final List<String> sizes;
    private final List<BigDecimal> maxDollars;

    BlockReader(ReadingBlockRepository blockRepository, ReadingBlockPostingRepository blockPostingRepository,
                JobPostingRepository jobPostingRepository, AnalysisService analysisService, RoundLock roundLock,
                TransactionTemplate transactionTemplate, @Value("${jobfinder.analysis.model}") String model,
                @Value("${jobfinder.analysis.blocks.sizes}") List<String> sizes,
                @Value("${jobfinder.analysis.blocks.max-dollars}") List<BigDecimal> maxDollars) {
        Assert.isTrue(!sizes.isEmpty() && sizes.size() == maxDollars.size() && sizes.getLast().equals(ALL),
                "jobfinder.analysis.blocks: every block needs a size and a maximum in dollars, and the last one reads \"all\"");
        this.blockRepository = blockRepository;
        this.blockPostingRepository = blockPostingRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.analysisService = analysisService;
        this.roundLock = roundLock;
        this.transactionTemplate = transactionTemplate;
        this.model = ClaudeModel.withId(model);
        this.sizes = sizes;
        this.maxDollars = maxDollars;
    }

    public List<Block> blocks() {
        List<Block> blocks = new ArrayList<>();
        int taken = 0;
        for (int number = 1; number <= sizes.size(); number++) {
            Block block = block(number, taken);
            taken += block.toRead();
            blocks.add(block);
        }
        return blocks;
    }

    /** True when the last block is approved: from then on every waiting posting is a new one. */
    boolean oldPostingsAreRead() {
        return blockRepository.countByApprovedAtIsNotNull() >= sizes.size();
    }

    /**
     * Starts the next block, or goes on with the one that stopped in the middle, without paying twice.
     * It answers as soon as the block is running: reading takes from some minutes to more than one hour.
     */
    public Block start() {
        CompletableFuture<Block> started = new CompletableFuture<>();
        Thread.ofVirtual().name("block").start(() -> {
            try {
                boolean mine = roundLock.tryRun(() -> {
                    int number = open();
                    started.complete(block(number));
                    read(number);
                    return true;
                }).orElse(false);
                if (!mine) {
                    started.completeExceptionally(new BlockRefused("Claude is already reading: wait for the end"));
                }
            } catch (RuntimeException e) {
                if (!started.completeExceptionally(e)) {
                    log.error("Block: it broke off, the same command goes on from there", e);
                }
            }
        });
        try {
            return started.join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : e;
        }
    }

    /** I looked at the answers of the other model, and the block went well. */
    public Block approve(int number) {
        change(number, block -> {
            if (!block.isChecked()) {
                throw new BlockRefused("Block " + number + " cannot be approved: the answers of the other model were not compared yet");
            }
            block.approved(Instant.now());
        });
        log.info("Block {}: approved", number);
        return block(number);
    }

    /** The other model answered about the whole sample. */
    void checked(int number) {
        change(number, block -> block.checked(Instant.now()));
    }

    ReadingBlock finishedBlock(int number) {
        return blockRepository.findById(number).filter(ReadingBlock::isFinished)
                .orElseThrow(() -> new BlockRefused("Block " + number + " is not read yet"));
    }

    private Block block(int number) {
        return block(number, 0);
    }

    /** @param taken how many of the waiting postings go to the blocks before this one */
    private Block block(int number, int taken) {
        BigDecimal max = maxDollars.get(number - 1);
        ReadingBlock block = blockRepository.findById(number).orElse(null);
        if (block == null) {
            int ads = toRead(number, taken).size();
            return new Block(number, Block.State.NOT_STARTED, ads, ads, 0, 0, 0, expected(ads), BigDecimal.ZERO, max, null);
        }
        List<ReadingBlockPosting> postings = blockPostingRepository.findByBlockNumberOrderById(number);
        int toRead = count(postings, null);
        Block.State state = block.isApproved() ? Block.State.APPROVED
                : block.isChecked() ? Block.State.TO_APPROVE
                : block.isFinished() ? Block.State.TO_CHECK
                : block.getStopped() != null ? Block.State.STOPPED : Block.State.READING;
        return new Block(number, state, postings.size(), toRead, count(postings, Outcome.READ), count(postings, Outcome.FAILED),
                count(postings, Outcome.GONE), expected(postings.size()), block.getDollars(), block.getMaxDollars(), block.getStopped());
    }

    /** The number of the block to read now. Called with the lock, so two commands cannot open the same block. */
    private int open() {
        int number = (int) blockRepository.countByApprovedAtIsNotNull() + 1;
        if (number > sizes.size()) {
            throw new BlockRefused("All the old ads are read: the new ones are read after every sync");
        }
        BigDecimal max = maxDollars.get(number - 1);
        transactionTemplate.executeWithoutResult(status -> {
            ReadingBlock block = blockRepository.findById(number).orElse(null);
            if (block == null) {
                List<Long> toRead = toRead(number, 0);
                if (toRead.isEmpty()) {
                    throw new BlockRefused("No ad is waiting to be read");
                }
                block = blockRepository.save(new ReadingBlock(number, max, Instant.now()));
                blockRepository.flush(); // the postings below point to it
                blockPostingRepository.saveAll(toRead.stream().map(id -> new ReadingBlockPosting(number, id)).toList());
            } else if (block.isFinished()) {
                throw new BlockRefused("Block " + number + " is read. Before the next one: check it and approve it");
            }
            block.running(max);
        });
        return number;
    }

    /** The newest postings first, like in the other rounds. */
    private List<Long> toRead(int number, int taken) {
        String size = sizes.get(number - 1);
        return jobPostingRepository.findWaiting().stream().map(WaitingPosting::id).skip(taken)
                .limit(size.equals(ALL) ? Long.MAX_VALUE : Long.parseLong(size)).toList();
    }

    private void read(int number) {
        List<Long> ids = blockPostingRepository.findByBlockNumberOrderById(number).stream()
                .filter(posting -> posting.getOutcome() == null).map(ReadingBlockPosting::getJobPostingId).toList();
        String stopped;
        try {
            stopped = analysisService.read(ids, new BlockAllowance(number)).stopped();
        } catch (RuntimeException e) {
            change(number, block -> block.stopped("it broke off: " + e.getMessage()));
            throw e;
        }
        int left = count(blockPostingRepository.findByBlockNumberOrderById(number), null);
        change(number, block -> {
            if (left == 0) {
                block.finished(Instant.now());
            } else {
                block.stopped(stopped != null ? stopped : "Claude did not answer about " + left + " ads");
            }
        });
        log.info("Block finished for now: {}", block(number));
    }

    private void change(int number, Consumer<ReadingBlock> change) {
        transactionTemplate.executeWithoutResult(status -> change.accept(blockRepository.findById(number)
                .orElseThrow(() -> new BlockRefused("Block " + number + " is not started"))));
    }

    private static int count(List<ReadingBlockPosting> postings, Outcome outcome) {
        return (int) postings.stream().filter(posting -> posting.getOutcome() == outcome).count();
    }

    static BigDecimal expected(int ads) {
        return A_READING.multiply(BigDecimal.valueOf(ads)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Everything is written down at once: after a restart the block knows what it has already read and spent. */
    private class BlockAllowance implements Allowance {

        private final int number;

        BlockAllowance(int number) {
            this.number = number;
        }

        @Override
        public String reached() {
            ReadingBlock block = blockRepository.findById(number).orElseThrow();
            return block.getDollars().add(QualityReader.AN_EXPENSIVE_READING).compareTo(block.getMaxDollars()) <= 0 ? null
                    : "the next reading could go over " + block.getMaxDollars().stripTrailingZeros().toPlainString() + " dollars";
        }

        @Override
        public void paid(TokenUsage usage) {
            change(number, block -> block.paid(costOf(usage, model)));
        }

        @Override
        public void tried(Long postingId, Outcome outcome) {
            if (outcome == Outcome.NO_ANSWER) {
                return; // still to read
            }
            transactionTemplate.executeWithoutResult(status ->
                    blockPostingRepository.findByBlockNumberAndJobPostingId(number, postingId).tried(outcome));
        }
    }
}
