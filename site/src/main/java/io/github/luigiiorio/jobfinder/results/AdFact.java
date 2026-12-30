package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * One row of the table of an ad: what the ad says, and where that comes from.
 *
 * @param says  null if the ad does not say it
 * @param quote the sentence of the ad, null if there is none
 * @param note  when it does not come from a sentence, a few words of ours. Null if there is nothing to add
 * @param sides what the ad says on each side, if it contradicts itself. Otherwise empty
 */
record AdFact(String name, String says, String quote, String note, List<SideInWords> sides) {

    /**
     * "The job page says" "hybrid", "The text says" "remote": "This is a fully remote role".
     *
     * @param answer null when the quote is enough
     * @param quote  null if it would only repeat the answer, or names a place that is not shown
     */
    record SideInWords(String who, String answer, String quote) {
    }

    /** @param says null if the ad does not say it */
    static AdFact of(String name, String says, Facts facts, Fact fact) {
        Origin origin = says == null ? null : facts.origins().get(fact);
        if (origin == null || LocationFilter.namesOutsidePlace(origin.evidence())) { // a place where a visa is needed is never shown
            return new AdFact(name, says, null, origin != null && origin.source() == Origin.Source.INFERRED ? "Estimated by AI" : null, List.of());
        }
        return origin.source() == Origin.Source.STATED ? new AdFact(name, says, origin.evidence(), null, List.of())
                : new AdFact(name, says, null, "Estimated by AI: " + origin.evidence(), List.of());
    }

    static AdFact notClear(String name, Fact fact, List<Side> sides) {
        return new AdFact(name, "The ad is not clear", null, null, IntStream.range(0, sides.size()).mapToObj(i -> {
            Side side = sides.get(i);
            boolean again = sides.stream().limit(i).anyMatch(before -> before.onTheJobPage() == side.onTheJobPage());
            String answer = answer(fact, side);
            boolean nothingToQuote = side.evidence().equalsIgnoreCase(answer) || LocationFilter.namesOutsidePlace(side.evidence());
            if (answer == null && nothingToQuote) {
                answer = String.join(", ", side.says());
            }
            return new SideInWords((side.onTheJobPage() ? "The job page" : "The text") + (again ? " also says" : " says"), answer,
                    nothingToQuote ? null : side.evidence());
        }).toList());
    }

    private static String answer(Fact fact, Side side) {
        String only = side.says().getFirst();
        String words = switch (fact) {
            case WORK_MODE -> Words.workMode(WorkMode.valueOf(only));
            case RESIDENCE -> Boolean.parseBoolean(only) ? Words.MUST_LIVE_THERE : "you don't need to live there already";
            default -> null; // two sentences on the languages explain themselves
        };
        return words == null ? null : words.toLowerCase(Locale.ROOT);
    }

    AdFact withNote(String other) {
        return new AdFact(name, says, null, other, sides);
    }
}
