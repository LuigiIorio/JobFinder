package io.github.luigiiorio.jobfinder.sync;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Knows at what times of the day the syncs are scheduled. */
@Component
public class SyncSchedule {

    private final List<LocalTime> times;
    private final ZoneId zone;

    public SyncSchedule(@Value("${jobfinder.sync.times}") List<String> times,
                        @Value("${jobfinder.sync.zone}") String zone) {
        this.times = times.stream().map(LocalTime::parse).toList();
        this.zone = ZoneId.of(zone);
    }

    /** The most recent scheduled sync time: one of today's, or yesterday's last one if today's have not come yet. */
    public Instant lastSyncTime(Instant now) {
        ZonedDateTime today = now.atZone(zone);
        return times.stream()
                .flatMap(time -> Stream.of(today.with(time), today.minusDays(1).with(time)))
                .map(ZonedDateTime::toInstant)
                .filter(time -> !time.isAfter(now))
                .max(Comparator.naturalOrder())
                .orElseThrow();
    }
}
