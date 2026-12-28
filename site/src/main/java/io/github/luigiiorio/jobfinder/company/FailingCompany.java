package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** A company whose sync is failing, as the API shows it. */
public record FailingCompany(
        @Schema(example = "Acme") String company,
        @Schema(description = "The system of its job board", example = "GREENHOUSE") AtsType atsType,
        @Schema(description = "Its name in the address of the job board", example = "acme") String boardSlug,
        @Schema(example = "2026-12-25T06:00:14Z") Instant failingSince,
        @Schema(example = "2") long daysFailing,
        @Schema(example = "2026-12-27T06:00:15Z") Instant lastFailedAt,
        @Schema(description = "The last sync that worked. Null if none ever did", example = "2026-12-24T18:00:13Z")
        Instant lastSyncedAt,
        @Schema(description = "Since when it is not synced any more, because its job board is not there. Null while it is still tried",
                example = "2026-12-31T06:00:15Z")
        Instant switchedOffAt) {

    static FailingCompany from(Company company, Instant now) {
        return new FailingCompany(company.getName(), company.getAtsType(), company.getBoardSlug(),
                company.getFailingSince(), company.daysFailing(now), company.getLastFailedAt(),
                company.getLastSyncedAt(), company.getSwitchedOffAt());
    }
}
