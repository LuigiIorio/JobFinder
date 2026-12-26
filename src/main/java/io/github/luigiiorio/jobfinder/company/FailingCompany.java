package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;

/** A company whose sync is failing, as the API shows it. lastSyncedAt is null if the sync never worked. */
public record FailingCompany(String company, AtsType atsType, String boardSlug, Instant failingSince,
                             long daysFailing, Instant lastFailedAt, Instant lastSyncedAt) {

    static FailingCompany from(Company company, Instant now) {
        return new FailingCompany(company.getName(), company.getAtsType(), company.getBoardSlug(),
                company.getFailingSince(), company.daysFailing(now), company.getLastFailedAt(),
                company.getLastSyncedAt());
    }
}
