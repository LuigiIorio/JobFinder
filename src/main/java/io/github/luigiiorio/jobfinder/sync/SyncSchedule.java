package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Knows at what time the daily sync is due. */
@Component
public class SyncSchedule {

    private final LocalTime time;
    private final ZoneId zone;

    public SyncSchedule(@Value("${jobfinder.sync.time}") String time, @Value("${jobfinder.sync.zone}") String zone) {
        this.time = LocalTime.parse(time);
        this.zone = ZoneId.of(zone);
    }

    /** The most recent daily sync time: today's, or yesterday's if today's has not come yet. */
    public Instant lastSyncTime(Instant now) {
        ZonedDateTime today = now.atZone(zone).with(time);
        ZonedDateTime last = today.toInstant().isAfter(now) ? today.minusDays(1) : today;
        return last.toInstant();
    }
}
