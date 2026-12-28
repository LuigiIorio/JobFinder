package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 07:00 and 19:00 in Berlin are 06:00 and 18:00 UTC in winter, 05:00 and 17:00 UTC in summer. */
class SyncScheduleTest {

    private final SyncSchedule schedule = new SyncSchedule(List.of("07:00", "19:00"), "Europe/Berlin");

    @Test
    void duringTheDayItIsTheMorningSync() {
        assertThat(lastSyncTime("2026-12-10T17:59:59Z")).isEqualTo("2026-12-10T06:00:00Z");
    }

    @Test
    void inTheEveningItIsTheEveningSync() {
        assertThat(lastSyncTime("2026-12-10T20:00:00Z")).isEqualTo("2026-12-10T18:00:00Z");
    }

    @Test
    void beforeTheMorningSyncItIsYesterdayEvening() {
        assertThat(lastSyncTime("2026-12-10T05:59:59Z")).isEqualTo("2026-12-09T18:00:00Z");
    }

    @Test
    void exactlyAtTheSyncTimeItIsThatSync() {
        assertThat(lastSyncTime("2026-12-10T06:00:00Z")).isEqualTo("2026-12-10T06:00:00Z");
        assertThat(lastSyncTime("2026-12-10T18:00:00Z")).isEqualTo("2026-12-10T18:00:00Z");
    }

    @Test
    void itFollowsSummerTime() {
        assertThat(lastSyncTime("2026-07-10T09:00:00Z")).isEqualTo("2026-07-10T05:00:00Z");
    }

    private Instant lastSyncTime(String now) {
        return schedule.lastSyncTime(Instant.parse(now));
    }
}
