package io.github.luigiiorio.jobfinder.analysis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Are the new postings read on their own? Only if the setting is on and all the old ones are read and approved. */
@Component
class AutomaticReading {

    private static final Logger log = LoggerFactory.getLogger(AutomaticReading.class);

    private final boolean setting;
    private final BlockReader blockReader;

    AutomaticReading(@Value("${jobfinder.analysis.automatic}") boolean setting, BlockReader blockReader) {
        this.setting = setting;
        this.blockReader = blockReader;
    }

    /** At every start, so that after an update the log says which version of the setting is online. */
    @EventListener(ApplicationReadyEvent.class)
    void sayIfItIsOn() {
        log.info("Automatic reading is {}", setting ? "on in the settings" : "off: new ads are read only by command");
    }

    boolean isOn() {
        return setting && blockReader.oldPostingsAreRead();
    }
}
