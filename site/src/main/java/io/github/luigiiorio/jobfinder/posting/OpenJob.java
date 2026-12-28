package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** An open posting as the API shows it. */
public record OpenJob(
        @Schema(example = "Acme") String company,
        @Schema(example = "Backend Engineer (Java)") String title,
        @Schema(description = "As the company wrote it", example = "Berlin, Germany") String location,
        @Schema(description = "The original ad", example = "https://job-boards.greenhouse.io/acme/jobs/1234567") String url,
        @Schema(example = "2026-12-22T09:30:00Z") Instant publishedAt,
        @Schema(description = "When it was last found on the job board of the company", example = "2026-12-27T06:00:12Z")
        Instant lastSeenAt) {
}
