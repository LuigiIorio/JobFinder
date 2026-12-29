package io.github.luigiiorio.jobfinder.sync;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/** What was downloaded less than three days ago is read from the disk: the command can stop and go on from there. */
class FileCache {

    private static final Duration FRESH = Duration.ofDays(3);

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20)).build();
    private final Path folder;

    FileCache(Path folder) {
        this.folder = folder;
    }

    /** The lines of a page, with some attempts if it does not answer. */
    List<String> lines(String address, String fileName) {
        return lines(fileName, () -> patiently(() -> get(address)));
    }

    /** The lines of a file. If it is not there, or it is old, it is made again. */
    List<String> lines(String fileName, Supplier<String> text) {
        Path file = folder.resolve(fileName);
        if (!isFresh(file)) {
            write(file, text.get());
        }
        try {
            return Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @param total how long the whole file is */
    record Part(byte[] bytes, long total) {
    }

    /** A piece of a big file, never more than one request a second: with six Common Crawl refused us (29 December 2026). */
    Part part(String address, long start, int length) {
        return patiently(() -> {
            sleep(Duration.ofSeconds(1));
            HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(address))
                    .header("Range", "bytes=" + start + "-" + (start + length - 1)), HttpResponse.BodyHandlers.ofByteArray(), 206);
            String range = response.headers().firstValue("Content-Range").orElseThrow(); // "bytes 0-99/1234"
            return new Part(response.body(), Long.parseLong(range.substring(range.indexOf('/') + 1)));
        });
    }

    private interface Request<T> {

        T send() throws IOException;
    }

    private static <T> T patiently(Request<T> request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return request.send();
            } catch (IOException e) {
                if (attempt == 4) {
                    throw new UncheckedIOException(e);
                }
                sleep(Duration.ofSeconds(20L * attempt));
            }
        }
    }

    String get(String address) throws IOException {
        return send(HttpRequest.newBuilder(URI.create(address)), HttpResponse.BodyHandlers.ofString(), 200).body();
    }

    private <T> HttpResponse<T> send(HttpRequest.Builder request, HttpResponse.BodyHandler<T> body, int expected) throws IOException {
        try {
            HttpResponse<T> response = http.send(request.timeout(Duration.ofSeconds(90)).build(), body);
            if (response.statusCode() != expected) {
                throw new IOException("status " + response.statusCode());
            }
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    static boolean isFresh(Path file) {
        try {
            return Files.exists(file) && Files.getLastModifiedTime(file).toInstant().isAfter(Instant.now().minus(FRESH));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, text.getBytes(StandardCharsets.UTF_8)); // unlike writeString it accepts half an emoji, and writes "?"
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
