package io.github.luigiiorio.jobfinder.analysis;

import java.util.Arrays;

/**
 * The models the app can use, with their prices in dollars per million tokens (December 2026).
 * Cached: the instructions, always the same. A model without a price here cannot be used: its cost would be unknown.
 */
public enum ClaudeModel {

    /** These prices hold for prompts up to 100,000 tokens: an ad with the instructions is far below. */
    HAIKU("claude-haiku-5-5", 0.10, 0.125, 0.01, 0.50),
    SONNET("claude-sonnet-5-6", 2.0, 2.5, 0.10, 10.0),
    OPUS("claude-opus-5-6", 4.0, 5.0, 0.20, 20.0);

    final String id;
    final double input;
    final double cacheWrite;
    final double cacheRead;
    final double output;

    ClaudeModel(String id, double input, double cacheWrite, double cacheRead, double output) {
        this.id = id;
        this.input = input;
        this.cacheWrite = cacheWrite;
        this.cacheRead = cacheRead;
        this.output = output;
    }

    static ClaudeModel withId(String id) {
        return Arrays.stream(values()).filter(model -> model.id.equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("jobfinder.analysis.model: unknown model " + id
                        + ", use one of " + Arrays.stream(values()).map(model -> model.id).toList()));
    }
}
