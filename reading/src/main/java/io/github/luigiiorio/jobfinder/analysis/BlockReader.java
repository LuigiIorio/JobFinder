package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.Assert;

/**
 * Reads many postings that arrive together in blocks. The first three were the old ones: 50, 100, then all the others together with
 * the ones read with older instructions. Then the ones that the wider title filter let in: 50, another 50 after the instructions
 * changed, then all that are waiting. The last one is for the ads of Teamtailor and Personio. A block starts only by command, and only
 * after the previous one was read, checked by another model and approved. It does not count for
 * the daily limit, because it has two limits of its own: a fixed list of postings, and a maximum in dollars.
 * Its postings leave in batches, one after the other until the list is over. After a restart it goes on by itself.
 */
@Service
public class BlockReader {

    private static final Logger log = LoggerFactory.getLogger(BlockReader.class);

    /** What one posting should cost in a batch: half of what the 50 of the first block cost, read one at a time (28 December 2026). */
    static final BigDecimal A_READING = new BigDecimal("0.0115");
    /** Every posting that is waiting, and also the ones read with older instructions. */
    private static final String ALL = "all";
    /** Every posting that is waiting. What was already read is not paid again. */
    private static final String WAITING = "waiting";

    private final ReadingBlockRepository blockRepository;
    private final ReadingBlockPostingRepository blockPostingRepository;
    private final ReadingBatchRepository batchRepository;
    private final ReadingBatchPostingRepository batchPostingRepository;
    private final ReadingRepository readingRepository;
    private final BatchReader batchReader;
    private final RoundLock roundLock;
    private final TransactionTemplate transactionTemplate;
    private final List<String> sizes;
    private final List<BigDecimal> maxDollars;

    BlockReader(ReadingBlockRepository blockRepository, ReadingBlockPostingRepository blockPostingRepository,
                ReadingBatchRepository batchRepository, ReadingBatchPostingRepository batchPostingRepository,
                ReadingRepository readingRepository, BatchReader batchReader, RoundLock roundLock,
                TransactionTemplate transactionTemplate,
                @Value("${jobfinder.analysis.blocks.sizes}") List<String> sizes,
                @Value("${jobfinder.analysis.blocks.max-dollars}") List<BigDecimal> maxDollars) {
        Assert.isTrue(!sizes.isEmpty() && sizes.size() == maxDollars.size() && List.of(ALL, WAITING).contains(sizes.getLast()),
                "jobfinder.analysis.blocks: every block needs a size and a maximum in dollars, and the last one reads \"all\" or \"waiting\"");
        this.blockRepository = blockRepository;
        this.blockPostingRepository = blockPostingRepository;
        this.batchRepository = batchRepository;
        this.batchPostingRepository = batchPostingRepository;
        this.readingRepository = readingRepository;
        this.batchReader = batchReader;
        this.roundLock = roundLock;
        this.transactionTemplate = transactionTemplate;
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

    /** Starts the next block, or goes on with the one that stopped in the middle, without paying twice. It answers at once. */
    public Block start() {
        int number = roundLock.tryRun(() -> {
            if (batchReader.isOut()) {
                throw alreadyReading();
            }
            return open();
        }).orElseThrow(BlockReader::alreadyReading);
        Thread.ofVirtual().name("block").start(this::check);
        return block(number);
    }

    static BlockRefused alreadyReading() {
        return new BlockRefused("Claude is already reading: wait for the end");
    }

    /**
     * Collects the answers of the batch that is out, whatever it is for, and then sends the next postings of the block that is
     * being read. It comes back every minute: this is also how everything goes on after a restart.
     */
    @Scheduled(initialDelayString = "${jobfinder.analysis.batch.check-every}", fixedDelayString = "${jobfinder.analysis.batch.check-every}")
    void check() {
        try {
            roundLock.tryRun(() -> {
                if (batchReader.collect()) {
                    blockRepository.findFirstByFinishedAtIsNullAndStoppedIsNullOrderByNumber().ifPresent(this::goOn);
                }
                return true;
            });
        } catch (ClaudeUnavailableException e) {
            log.warn("Batch: Claude does not answer, the next check tries again: {}", e.getMessage());
        } catch (RuntimeException e) {
            log.error("Batch: the check broke off, the next one tries again", e);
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
            return new Block(number, Block.State.NOT_STARTED, ads, ads, 0, 0, 0, expected(ads), BigDecimal.ZERO, max, 0, null);
        }
        List<ReadingBlockPosting> postings = blockPostingRepository.findByBlockNumberOrderById(number);
        int toRead = count(postings, null);
        Block.State state = block.isApproved() ? Block.State.APPROVED
                : block.isChecked() ? Block.State.TO_APPROVE
                : block.isFinished() ? Block.State.TO_CHECK
                : block.getStopped() != null ? Block.State.STOPPED : Block.State.READING;
        return new Block(number, state, postings.size(), toRead, count(postings, Outcome.READ), count(postings, Outcome.FAILED),
                count(postings, Outcome.GONE), expected(postings.size()), block.getDollars(), block.getMaxDollars(), inABatch(number), block.getStopped());
    }

    /** The number of the block to read now. Called with the lock, so two commands cannot open the same block. */
    private int open() {
        int number = (int) blockRepository.countByApprovedAtIsNotNull() + 1;
        if (number > sizes.size()) {
            throw new BlockRefused("All the blocks are read: the new ads are read after each download, when the automatic reading is on");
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

    /** The newest postings first. */
    private List<Long> toRead(int number, int taken) {
        String size = sizes.get(number - 1);
        Stream<Long> waiting = readingRepository.findWaiting().stream().map(WaitingPosting::id).skip(taken);
        return switch (size) {
            case ALL -> Stream.concat(waiting, readingRepository.findReadWithOtherInstructions(Instructions.HASH).stream()).toList();
            case WAITING -> waiting.toList();
            default -> waiting.limit(Long.parseLong(size)).toList();
        };
    }

    private void goOn(ReadingBlock block) {
        int number = block.getNumber();
        int room = batchReader.roomFor(block.getMaxDollars().subtract(block.getDollars()));
        int sent;
        try {
            sent = batchReader.send(toRead(number), ReadingBatch.Purpose.BLOCK, number, room);
        } catch (ClaudeUnavailableException e) {
            if (e.canWorkLater()) {
                throw e;
            }
            change(number, now -> now.stopped("Claude refused the ads: " + e.getMessage()));
            log.error("Block {}: stopped, Claude refused the ads", number, e);
            return;
        }
        if (sent > 0) {
            return;
        }
        int left = toRead(number).size();
        change(number, now -> {
            if (left == 0) {
                now.finished(Instant.now());
            } else {
                now.stopped("the other " + left + " ads could go over " + now.getMaxDollars().stripTrailingZeros().toPlainString() + " dollars");
            }
        });
        log.info("Block finished for now: {}", block(number));
    }

    private List<Long> toRead(int number) {
        return blockPostingRepository.findByBlockNumberOrderById(number).stream()
                .filter(posting -> posting.getOutcome() == null).map(ReadingBlockPosting::getJobPostingId).toList();
    }

    /** How many postings of this block are at Claude now. */
    private int inABatch(int number) {
        return batchRepository.findByFinishedAtIsNull().filter(batch -> Integer.valueOf(number).equals(batch.getBlockNumber()))
                .map(batch -> batchPostingRepository.countByBatchIdAndOutcomeIsNull(batch.getId())).orElse(0);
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
}
