package io.github.luigiiorio.jobfinder.company;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** When does a company have to be synced? The scheduled sync here is once a day, at 06:00 UTC. */
class CompanyTest {

    private static final Instant TODAY = Instant.parse("2026-12-10T06:00:00Z");
    private static final Instant TOMORROW = TODAY.plus(Duration.ofDays(1));

    private final Company company = new Company();

    @Test
    void neverSyncedCompanyNeedsSync() {
        assertThat(company.needsSync(TODAY, 3)).isTrue();
    }

    @Test
    void syncedCompanyWaitsForTheNextDay() {
        company.syncSucceeded(TODAY.plusSeconds(10), 12);

        assertThat(company.needsSync(TODAY, 3)).isFalse();
        assertThat(company.needsSync(TOMORROW, 3)).isTrue();
    }

    @Test
    void theFirstSyncIsRememberedForever() {
        company.syncFailed(TODAY, TODAY);
        assertThat(company.getFirstSyncedAt()).isNull();

        company.syncSucceeded(TODAY, 12);
        company.syncSucceeded(TOMORROW, 12);
        assertThat(company.getFirstSyncedAt()).isEqualTo(TODAY);
    }

    @Test
    void afterThreeFailuresItStopsUntilTheNextDay() {
        fail(TODAY, 2);
        assertThat(company.needsSync(TODAY, 3)).isTrue();

        fail(TODAY, 1);
        assertThat(company.needsSync(TODAY, 3)).isFalse();
        assertThat(company.needsSync(TOMORROW, 3)).isTrue();
    }

    @Test
    void attemptsStartAgainFromOneTheNextDay() {
        fail(TODAY, 3);
        fail(TOMORROW, 1);

        assertThat(company.getFailedAttempts()).isEqualTo(1);
        assertThat(company.needsSync(TOMORROW, 3)).isTrue();
    }

    @Test
    void daysFailingAreCountedFromTheFirstFailureUntilASuccess() {
        fail(TODAY, 3);
        fail(TOMORROW, 3);
        Instant threeDaysLater = TODAY.plus(Duration.ofDays(3)).plusSeconds(60);
        assertThat(company.daysFailing(threeDaysLater)).isEqualTo(3);

        company.syncSucceeded(threeDaysLater, 12);
        assertThat(company.daysFailing(threeDaysLater)).isZero();
    }

    private void fail(Instant syncTime, int times) {
        for (int i = 0; i < times; i++) {
            company.syncFailed(syncTime.plusSeconds(10), syncTime);
        }
    }
}
