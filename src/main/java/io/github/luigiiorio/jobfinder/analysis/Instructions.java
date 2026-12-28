package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;

/** The rules Claude follows. The page of the quality check shows the same text, so the two of us never follow different rules. */
public final class Instructions {

    // Git can change the line endings from one computer to another: they are not a change of the instructions
    static final String TEXT = read().replace("\r\n", "\n");

    private Instructions() {
    }

    /** The rule of one fact, word for word. */
    public static String ruleOf(Fact fact) {
        String start = "- " + nameOf(fact) + ": ";
        String rule = TEXT.lines().filter(line -> line.startsWith(start)).findFirst().orElseThrow()
                .substring(start.length()).replace("`", "");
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
        };
    }

    private static String read() {
        try {
            return new ClassPathResource("analysis-instructions.md").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
