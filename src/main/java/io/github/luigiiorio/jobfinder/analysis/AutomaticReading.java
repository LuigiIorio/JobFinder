package io.github.luigiiorio.jobfinder.analysis;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Are the new postings read on their own? Only if the setting is on and all the old ones are read and approved. */
@Component
public class AutomaticReading {

    private final boolean setting;
    private final BlockReader blockReader;

    AutomaticReading(@Value("${jobfinder.analysis.automatic}") boolean setting, BlockReader blockReader) {
        this.setting = setting;
        this.blockReader = blockReader;
    }

    public boolean isOn() {
        return setting && blockReader.oldPostingsAreRead();
    }
}
