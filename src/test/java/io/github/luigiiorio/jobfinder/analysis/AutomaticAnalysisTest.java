package io.github.luigiiorio.jobfinder.analysis;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** What the reading does every hour. */
class AutomaticAnalysisTest {

    private final AnalysisService analysisService = mock(AnalysisService.class);
    private final AutomaticReading automaticReading = mock(AutomaticReading.class);
    private final ReadingOutbox readingOutbox = mock(ReadingOutbox.class);
    private final AutomaticAnalysis automaticAnalysis = new AutomaticAnalysis(analysisService, automaticReading, readingOutbox);

    @Test
    void itReadsWhatIsWaiting() {
        when(automaticReading.isOn()).thenReturn(true);

        automaticAnalysis.check();

        verify(analysisService, timeout(5000)).analyzeWaiting(Integer.MAX_VALUE);
    }

    /** Otherwise the old postings would be read here, 50 a day, without any check. The results not sent yet go anyway. */
    @Test
    void nothingIsReadBeforeTheOldPostingsAreRead() {
        automaticAnalysis.check();

        verify(readingOutbox, timeout(5000)).sendNew();
        verify(automaticReading, timeout(5000)).isOn();
        verify(analysisService, after(300).never()).analyzeWaiting(anyInt());
    }
}
