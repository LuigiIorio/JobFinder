package io.github.luigiiorio.jobfinder.analysis;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AutomaticAnalysisTest {

    private final BatchReader batchReader = mock(BatchReader.class);
    private final ReadingRepository readingRepository = mock(ReadingRepository.class);
    private final DailyLimit dailyLimit = mock(DailyLimit.class);
    private final RoundLock roundLock = mock(RoundLock.class);
    private final AutomaticReading automaticReading = mock(AutomaticReading.class);
    private final ReadingOutbox readingOutbox = mock(ReadingOutbox.class);
    private final AutomaticAnalysis automaticAnalysis =
            new AutomaticAnalysis(batchReader, readingRepository, dailyLimit, roundLock, automaticReading, readingOutbox);

    @BeforeEach
    void twoAdsAreWaiting() {
        when(roundLock.tryRun(any())).thenAnswer(call -> Optional.of(call.<Supplier<?>>getArgument(0).get()));
        when(readingRepository.findWaiting()).thenReturn(List.of(new WaitingPosting(7L, "Backend Developer", false), new WaitingPosting(5L, "DevOps", false)));
        when(dailyLimit.left(any())).thenReturn(50);
    }

    @Test
    void theNewAdsLeaveInOneBatchUpToTheDailyLimit() {
        when(automaticReading.isOn()).thenReturn(true);

        automaticAnalysis.readTheNewOnes();

        verify(batchReader).send(List.of(7L, 5L), ReadingBatch.Purpose.NEW, null, 50);
    }

    /** Off, or the old postings are not all read: they would be read here without any check. */
    @Test
    void whenItIsOffNothingLeaves() {
        automaticAnalysis.readTheNewOnes();

        verify(batchReader, never()).send(any(), any(), any(), anyInt());
    }

    @Test
    void whileABatchIsOutNothingLeaves() {
        when(automaticReading.isOn()).thenReturn(true);
        when(batchReader.isOut()).thenReturn(true);

        automaticAnalysis.readTheNewOnes();

        verify(batchReader, never()).send(any(), any(), any(), anyInt());
    }

    @Test
    void theResultsNotSentYetGoAnyway() {
        automaticAnalysis.sendTheRest();

        verify(readingOutbox, timeout(5000)).sendNew();
    }
}
