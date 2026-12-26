package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** 06:00 in Berlin is 05:00 UTC in winter and 04:00 UTC in summer. */
class SyncScheduleTest {

    private final SyncSchedule schedule = new SyncSchedule("06:00", "Europe/Berlin");

    @Test
    void afterSixItIsToday() {
        assertThat(lastSyncTime("2026-12-10T09:00:00Z")).isEqualTo("2026-12-10T05:00:00Z");
    }

    @Test
    void beforeSixItIsYesterday() {
        assertThat(lastSyncTime("2026-12-10T04:59:59Z")).isEqualTo("2026-12-09T05:00:00Z");
    }

    @Test
    void exactlyAtSixItIsToday() {
        assertThat(lastSyncTime("2026-12-10T05:00:00Z")).isEqualTo("2026-12-10T05:00:00Z");
    }

    @Test
    void itFollowsSummerTime() {
        assertThat(lastSyncTime("2026-07-10T09:00:00Z")).isEqualTo("2026-07-10T04:00:00Z");
    }

    private Instant lastSyncTime(String now) {
        return schedule.lastSyncTime(Instant.parse(now));
    }
}
