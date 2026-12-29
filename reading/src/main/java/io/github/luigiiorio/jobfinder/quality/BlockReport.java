package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.BlockCheck.Compared;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Side;

/** Writes only the ads where the app and the other model do not agree (Markdown): who is right, I decide. */
final class BlockReport {

    /** All the facts but the level, as in the quality check: the level is an estimate, so it is only for information. */
    private static final List<JudgedFact> FACTS = Stream.of(JudgedFact.values()).filter(fact -> fact != JudgedFact.SENIORITY).toList();

    private final int block;
    private final String otherModel;
    private final String site;
    private final List<Compared> all;
    private final StringBuilder text = new StringBuilder();

    /** @param site the address of the site, for the links to the ads */
    BlockReport(int block, String otherModel, String site, List<Compared> all) {
        this.block = block;
        this.otherModel = otherModel;
        this.site = site;
        this.all = all;
    }

    /** False if an answer is missing or cannot be used: the check is not finished. */
    boolean complete() {
        return all.stream().noneMatch(ad -> ad.problem() != null);
    }

    int ads() {
        return comparable().size();
    }

    int same() {
        return (int) comparable().stream().filter(ad -> differences(ad, FACTS).isEmpty()).count();
    }

    String write() {
        line("# Block " + block + ", checked by " + otherModel).line("");
        line("**The app and the other model agree on " + same() + " ads of " + ads() + "." + (complete() ? "" : " NOT FINISHED, see the end.") + "**").line("");
        line("Below there are only the ads where they do not. The other model can be wrong too.");
        differences(FACTS);
        List<Compared> level = comparable().stream().filter(ad -> !differences(ad, List.of(JudgedFact.SENIORITY)).isEmpty()).toList();
        if (!level.isEmpty()) {
            line("").line("## Only for information: the level").line("");
            line("It is an estimate, so it does not count. Different in " + level.size() + " ads of " + ads() + ".");
            differences(List.of(JudgedFact.SENIORITY));
        }
        long changed = all.stream().filter(Compared::changed).count();
        if (changed > 0) {
            line("").line("Left out: " + changed + " ads, because the company changed their text in the meantime.");
        }
        if (!complete()) {
            line("").line("## Answers to write again").line("");
            all.stream().filter(ad -> ad.problem() != null).forEach(ad -> line("- `answers/" + ad.id() + ".json`: " + cell(ad.problem())));
        }
        return text.toString();
    }

    private void differences(List<JudgedFact> facts) {
        for (Compared ad : comparable()) {
            List<JudgedFact> different = differences(ad, facts);
            if (different.isEmpty()) {
                continue;
            }
            line("").line("### [" + cell(ad.title()) + ", " + cell(ad.company()) + "](" + site + "/postings/" + ad.id() + ")").line("");
            line("| Question | The app says | The other model says | Sentence of the app | Sentence of the other model |").line("|---|---|---|---|---|");
            different.forEach(fact -> line("| " + fact.question() + " | " + cell(fact.words(fact.of(ad.app()))) + " | "
                    + cell(fact.words(fact.of(ad.other()))) + " | " + sentence(fact, ad.app()) + " | " + sentence(fact, ad.other()) + " |"));
        }
    }

    private List<Compared> comparable() {
        return all.stream().filter(ad -> ad.other() != null).toList();
    }

    private static List<JudgedFact> differences(Compared ad, List<JudgedFact> facts) {
        return facts.stream().filter(fact -> !fact.same(fact.of(ad.app()), fact.of(ad.other()))).toList();
    }

    private static String sentence(JudgedFact fact, Facts facts) {
        List<Side> sides = facts.unclear().getOrDefault(fact.origin(), List.of());
        if (!sides.isEmpty()) {
            return sides.stream().map(side -> (side.onTheJobPage() ? "job page: \"" : "\"") + cell(side.evidence()) + "\"").collect(Collectors.joining(" / "));
        }
        Origin origin = facts.origins().get(fact.origin());
        if (origin == null) {
            return "none: the ad does not say it";
        }
        return origin.source() == Origin.Source.STATED ? "\"" + cell(origin.evidence()) + "\"" : "none, it explains: " + cell(origin.evidence());
    }

    /** One line, and no character that breaks a table. */
    private static String cell(String value) {
        return value.replaceAll("\\s+", " ").replace("|", "\\|").strip();
    }

    private BlockReport line(String line) {
        text.append(line).append('\n');
        return this;
    }
}
