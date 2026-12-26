package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

/** An open posting as the API shows it. lastSeenAt: when it was last found on the company's job board. */
public record OpenJob(String company, String title, String location, String url, Instant publishedAt,
                      Instant lastSeenAt) {
}
