package io.github.luigiiorio.jobfinder.results;

import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * One row of the table of an ad: what the ad says, and where that comes from.
 *
 * @param says  null if the ad does not say it
 * @param quote the sentence of the ad, null if there is none
 * @param note  when it does not come from a sentence, a few words of ours. Null if there is nothing to add
 */
record AdFact(String name, String says, String quote, String note) {

    /** @param says null if the ad does not say it */
    static AdFact of(String name, String says, Facts facts, Fact fact) {
        Origin origin = says == null ? null : facts.origins().get(fact);
        if (origin == null || LocationFilter.namesOutsidePlace(origin.evidence())) { // a place where a visa is needed is never shown
            return new AdFact(name, says, null, origin != null && origin.source() == Origin.Source.INFERRED ? "Estimated by AI" : null);
        }
        return origin.source() == Origin.Source.STATED ? new AdFact(name, says, origin.evidence(), null)
                : new AdFact(name, says, null, "Estimated by AI: " + origin.evidence());
    }

    AdFact withNote(String other) {
        return new AdFact(name, says, null, other);
    }
}
