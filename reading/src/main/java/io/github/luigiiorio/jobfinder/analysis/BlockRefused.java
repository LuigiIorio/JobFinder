package io.github.luigiiorio.jobfinder.analysis;

/** This command cannot be done now. The message says what comes first. */
public class BlockRefused extends RuntimeException {

    public BlockRefused(String message) {
        super(message);
    }
}
