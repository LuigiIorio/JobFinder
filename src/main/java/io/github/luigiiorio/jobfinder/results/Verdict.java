package io.github.luigiiorio.jobfinder.results;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/** Is this posting for me? Never saved: it is worked out from the facts every time. */
public enum Verdict {

    PASS,
    /** Not a software developer job, or a visa is needed. */
    FAIL,
    /** The app cannot tell: something essential is unknown, or the analysis failed. */
    NEEDS_REVIEW;

    /** Only the rules that hold for every search. The filters of the user come after: see FilterSettings. */
    public static Verdict of(Analysis analysis, AnalysisStatus status) {
        if (status == AnalysisStatus.FAILED) {
            return NEEDS_REVIEW; // the facts are about an older text
        }
        if (Boolean.FALSE.equals(analysis.getSoftwareDeveloper())
                || AllowedCountries.isOutside(analysis.getCountries())) {
            return FAIL;
        }
        return analysis.getSoftwareDeveloper() == null || analysis.getCountries().isEmpty() ? NEEDS_REVIEW : PASS;
    }
}
