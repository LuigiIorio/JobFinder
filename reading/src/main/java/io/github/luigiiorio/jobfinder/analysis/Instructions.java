package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.core.io.ClassPathResource;

/** The rules Claude follows. The page of the quality check shows the same text, so the two of us never follow different rules. */
public final class Instructions {

    // Git can change the line endings from one computer to another: they are not a change of the instructions
    static final String TEXT = read().replace("\r\n", "\n");
    /** Which version they are: it changes with every change of the text. */
    static final String HASH = hash();

    private Instructions() {
    }

    /** The rule of one fact, word for word. */
    public static String ruleOf(Fact fact) {
        String start = "- " + nameOf(fact) + ": ";
        List<String> lines = TEXT.lines().toList();
        int first = IntStream.range(0, lines.size()).filter(i -> lines.get(i).startsWith(start)).findFirst().orElseThrow();
        // The lines under a rule are its cases
        String rule = Stream.concat(Stream.of(lines.get(first).substring(start.length())),
                lines.stream().skip(first + 1L).takeWhile(line -> line.startsWith("  - ")).map(line -> line.substring(4)))
                .collect(Collectors.joining(" ")).replace("`", "");
        return Character.toUpperCase(rule.charAt(0)) + rule.substring(1);
    }

    private static String nameOf(Fact fact) {
        return switch (fact) {
            case SOFTWARE_DEVELOPER -> "softwareDeveloper";
            case PLACE -> "place";
            case MIN_YEARS -> "minYears";
            case SENIORITY -> "seniority";
            case LANGUAGES -> "requiredLanguages";
            case RESIDENCE -> "residenceRequired";
            case WORK_MODE -> "workMode";
            case CONTRACT_TYPE -> "contractType";
            case PROGRAMMING_LANGUAGES -> "requiredProgrammingLanguages";
        };
    }

private static String hash() {
    try {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(TEXT.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("SHA-256 is always available in Java", e);
    }
}

private static String read() {
        try {
            return new ClassPathResource("analysis-instructions.md").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
