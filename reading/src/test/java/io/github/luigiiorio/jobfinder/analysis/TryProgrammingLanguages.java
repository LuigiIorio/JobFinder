package io.github.luigiiorio.jobfinder.analysis;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Has Claude read the ads of a folder and writes the programming languages it found: it spends real money, and stops before the
 * maximum. One file for each ad: the title, the place and then the text. No database is touched.
 */
public class TryProgrammingLanguages {

    private static final BigDecimal MOST_DOLLARS = new BigDecimal("0.50");

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        List<Path> ads;
        try (Stream<Path> files = Files.list(folder)) {
            ads = files.filter(file -> file.toString().endsWith(".txt")).sorted().toList();
        }
        ClaudeClient claude = new ClaudeClient();
        BigDecimal spent = BigDecimal.ZERO;
        StringBuilder report = new StringBuilder("| Ad | Sentence | Found |\n|---|---|---|\n");
        for (Path ad : ads) {
            if (spent.add(QualityReader.AN_EXPENSIVE_READING).compareTo(MOST_DOLLARS) > 0) {
                System.out.println("Stopped: the next ad could go over " + MOST_DOLLARS + " dollars");
                break;
            }
            String[] parts = Files.readString(ad).replace("\r\n", "\n").split("\n", 3);
            JobText text = JobText.of(parts[0], parts[1], parts[2]);
            ClaudeClient.Answer answer = claude.read(text, ClaudeModel.OPUS);
            spent = spent.add(answer.usage().dollars(ClaudeModel.OPUS));
            String row = ad.getFileName() + " " + parts[0] + " | " + (answer.problem() == null ? found(answer.facts(), text) : " | " + answer.problem());
            report.append("| ").append(row).append(" |\n");
            System.out.println(row);
        }
        report.append("\n").append(spent).append(" dollars\n");
        Files.writeString(folder.resolve("result.md"), report);
        System.out.println(spent + " dollars. The answers are in " + folder.resolve("result.md"));
    }

    private static String found(PostingAnswer answer, JobText text) {
        Facts facts;
        try {
            facts = AnswerChecker.check(answer, text);
        } catch (UnusableAnswerException e) {
            return " | " + e.getMessage();
        }
        Origin origin = facts.origins().get(Fact.PROGRAMMING_LANGUAGES);
        boolean lost = origin == null && !answer.requiredProgrammingLanguages().languages().isEmpty();
        return (origin == null ? "" : origin.evidence().replaceAll("\\s+", " ").replace("|", "\\|")) + " | "
                + (lost ? "dropped, the sentence is not in the ad: " + answer.requiredProgrammingLanguages() : facts.programmingLanguages().stream()
                .map(language -> language.name() + (language.minYears() == null ? "" : ", " + language.minYears() + "+ years")
                        + (language.oneIsEnough() ? " (one is enough)" : "")).collect(Collectors.joining("; ")));
    }
}
