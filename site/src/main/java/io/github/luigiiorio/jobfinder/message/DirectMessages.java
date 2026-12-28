package io.github.luigiiorio.jobfinder.message;

import io.github.luigiiorio.jobfinder.analysis.AnalysisUpdater;
import io.github.luigiiorio.jobfinder.analysis.ReadingList;
import io.github.luigiiorio.jobfinder.analysis.ReadingMessage;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Without Kafka: the message goes straight to who needs it, in the same app. */
@Component
@ConditionalOnProperty(name = "jobfinder.kafka.enabled", havingValue = "false", matchIfMissing = true)
class DirectMessages implements Messages {

    private final ReadingList readingList;
    private final AnalysisUpdater analysisUpdater;

    DirectMessages(ReadingList readingList, AnalysisUpdater analysisUpdater) {
        this.readingList = readingList;
        this.analysisUpdater = analysisUpdater;
    }

    @Override
    public void send(PostingMessage posting) {
        readingList.receive(posting);
    }

    @Override
    public void send(ReadingMessage reading) {
        analysisUpdater.receive(reading);
    }
}
