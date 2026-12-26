package io.github.luigiiorio.jobfinder.posting;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/** What a job board tells us about a posting, already checked: no field is missing. */
public record PostingContent(String title, String location, String description, String url, Instant publishedAt) {

    /** Fingerprint of the fields the analysis reads: if it changes, the posting is analyzed again. */
    public String hash() {
        String text = title + "\n" + location + "\n" + description;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in Java", e);
        }
    }
}
