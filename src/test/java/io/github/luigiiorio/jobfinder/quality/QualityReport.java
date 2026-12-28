package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.quality.QualityComparison.Ad;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Difference;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Score;
import io.github.luigiiorio.jobfinder.quality.QualityComparison.Search;

/** Writes the comparison in plain words (Markdown), to see which answers are wrong and who is right. */
final class QualityReport {

    private static final String PAGE = "http://localhost:8080/quality-check/";

    private final String title;
    private final QualityComparison comparison;
    private final StringBuilder text = new StringBuilder();

    private QualityReport(String title, QualityComparison comparison) {
        this.title = title;
        this.comparison = comparison;
    }

    static String of(String title, QualityComparison comparison) {
        return new QualityReport(title, comparison).write();
    }

    /** The result in one line. */
    static String headline(QualityComparison comparison) {
        Score score = comparison.score();
        String result = !comparison.complete() ? "NOT FINISHED, only " + score.total() + " of " + comparison.postings() + " ads can be compared"
                : score.reachesTheGoal() ? "GOAL REACHED" : "GOAL NOT REACHED";
        return words(score) + " correct. The goal is 9 out of 10: " + result;
    }

    private String write() {
        line("# Quality check, " + title).line("").line("**" + headline(comparison) + ".**").line("");
        line("An ad is correct only if all these " + QualityComparison.IN_THE_SCORE.size() + " facts are the same for me and for Claude: "
                + QualityComparison.IN_THE_SCORE.stream().map(QualityReport::question).collect(Collectors.joining(", ")) + ".").line("");
        line("| Ads | Correct |").line("|---|---|");
        line("| All | " + words(comparison.score()) + " |");
        line("| Judged while seeing the answers of Claude | " + words(QualityComparison.score(comparison.ads(false))) + " |");
        line("| Judged without seeing them | " + words(QualityComparison.score(comparison.ads(true))) + " |");
        wrongAnswers();
        questions();
        blindAds();
        level();
        searches();
        return text.toString();
    }

    private void wrongAnswers() {
        title("Wrong answers");
        List<Ad> wrongAds = comparison.ads().stream().filter(ad -> !ad.correct()).toList();
        if (wrongAds.isEmpty()) {
            line("None.");
        }
        for (Ad ad : wrongAds) {
            line("### " + link(ad) + (ad.blind() ? " (judged without seeing Claude)" : "")).line("");
            if (ad.claude() == null) {
                line("The answer of Claude cannot be used: " + cell(ad.problem())).line("");
                continue;
            }
            line("| Question | I said | Claude said | What the ad says |").line("|---|---|---|---|");
            ad.wrongAnswers().forEach(wrong -> line("| " + question(wrong.fact()) + " | " + answers(wrong) + " |"));
            line("");
        }
    }

    private void questions() {
        title("Wrong answers, question by question");
        line("| Question | Seeing Claude | Without seeing it |").line("|---|---|---|");
        for (JudgedFact fact : QualityComparison.IN_THE_SCORE) {
            line("| " + question(fact) + " | " + wrong(comparison.ads(false), fact) + " | " + wrong(comparison.ads(true), fact) + " |");
        }
    }

    private void blindAds() {
        title("The ads judged without seeing the answers of Claude");
        line("If there are many more mistakes here than in the other ads, seeing the answers of Claude influences me.").line("");
        line("| Ad | Correct | Wrong answers |").line("|---|---|---|");
        comparison.ads(true).forEach(ad -> line("| " + link(ad) + " | " + (ad.correct() ? "yes" : "**no**") + " | " + summary(ad) + " |"));
    }

    private void level() {
        title("Only for information: the level");
        List<Ad> read = read(comparison.ads());
        List<Ad> different = read.stream().filter(ad -> ad.levelDifference().isPresent()).toList();
        line("It is an estimate, so it is not in the score. The same in " + words(new Score(read.size() - different.size(), read.size())) + ".");
        if (!different.isEmpty()) {
            line("").line("| Ad | I said | Claude said | What the ad says |").line("|---|---|---|---|");
            different.forEach(ad -> line("| " + link(ad) + " | " + answers(ad.levelDifference().orElseThrow()) + " |"));
        }
    }

    private void searches() {
        title("Only for information: the searches");
        line("How many ads end in the same way (shown, hidden or to review) with my answers and with the ones of Claude.").line("");
        line("| Search | What it looks for | The same | Different |").line("|---|---|---|---|");
        for (Search search : QualityComparison.SEARCHES) {
            search(search.name(), search.description(), comparison.ads().stream().filter(ad -> !ad.sameResult(search)).toList());
        }
        search("Both together", "", comparison.ads().stream().filter(ad -> !ad.sameResult()).toList());
    }

    private void search(String name, String description, List<Ad> different) {
        int all = comparison.ads().size();
        line("| " + name + " | " + description + " | " + words(new Score(all - different.size(), all)) + " | "
                + different.stream().map(ad -> "[" + ad.number() + "](" + PAGE + ad.number() + ")").collect(Collectors.joining(", ")) + " |");
    }

    /** What I said, what Claude said, and the sentence of the ad: the last three columns of a table. */
    private static String answers(Difference difference) {
        String sentence = difference.claude().isEmpty() ? "no sentence: for Claude the ad does not say it"
                : difference.origin() == null ? "no sentence saved" : switch (difference.origin().source()) {
            case STATED -> "\"" + cell(difference.origin().evidence()) + "\"";
            case INFERRED -> "no sentence, Claude explains: " + cell(difference.origin().evidence());
        };
        return answer(difference.fact(), difference.mine()) + " | " + answer(difference.fact(), difference.claude()) + " | " + sentence;
    }

    private static String summary(Ad ad) {
        if (ad.claude() == null) {
            return "the answer of Claude cannot be used";
        }
        return ad.correct() ? "none" : ad.wrongAnswers().stream()
                .map(wrong -> question(wrong.fact()) + ": I said " + answer(wrong.fact(), wrong.mine())
                        + ", Claude " + answer(wrong.fact(), wrong.claude())).collect(Collectors.joining("; "));
    }

    private static String wrong(List<Ad> ads, JudgedFact fact) {
        List<Ad> read = read(ads);
        long wrong = read.stream().flatMap(ad -> ad.wrongAnswers().stream()).filter(difference -> difference.fact() == fact).count();
        return wrong + " of " + read.size();
    }

    /** An ad without a usable answer has nothing to compare question by question. */
    private static List<Ad> read(List<Ad> ads) {
        return ads.stream().filter(ad -> ad.claude() != null).toList();
    }

    private static String link(Ad ad) {
        return "[" + ad.number() + ". " + cell(ad.title()) + ", " + cell(ad.company()) + "](" + PAGE + ad.number() + ")";
    }

    private static String words(Score score) {
        return score.good() + " of " + score.total()
                + (score.total() == 0 ? "" : " (" + score.good() * 100 / score.total() + "%)");
    }

    private static String question(JudgedFact fact) {
        return switch (fact) {
            case SOFTWARE_DEVELOPER -> "Software developer";
            case COUNTRIES -> "Countries";
            case CITIES -> "Cities";
            case WORK_MODE -> "Home or office";
            case MIN_YEARS -> "Minimum years";
            case SENIORITY -> "Level";
            case LANGUAGES -> "Languages required";
            case RESIDENCE -> "Must already live there";
        };
    }

    private static String answer(JudgedFact fact, List<String> answer) {
        if (answer.isEmpty()) {
            return "not stated";
        }
        Stream<String> values = answer.stream();
        return cell(switch (fact) {
            case COUNTRIES -> values.map(QualityService::countryName).collect(Collectors.joining(", "));
            case SOFTWARE_DEVELOPER -> answer.contains("true") ? "yes" : "no";
            case RESIDENCE -> answer.contains("true") ? "yes" : "no";
            default -> values.collect(Collectors.joining(", "));
        });
    }

    /** One line, and no character that breaks a table. */
    private static String cell(String value) {
        return value.replaceAll("\\s+", " ").replace("|", "\\|").strip();
    }

    private void title(String title) {
        line("").line("## " + title).line("");
    }

    private QualityReport line(String line) {
        text.append(line).append('\n');
        return this;
    }
}
