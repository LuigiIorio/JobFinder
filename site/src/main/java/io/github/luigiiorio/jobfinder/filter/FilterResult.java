package io.github.luigiiorio.jobfinder.filter;

/**
 * What one filter says about one posting.
 *
 * @param strict true if a posting that does not say it must be hidden
 */
public record FilterResult(FilterName filter, Answer answer, boolean strict) {

    public enum Answer {
        YES, NO,
        /** The posting does not say it. */
        UNKNOWN,
        /** The filter is off or empty, or it has nothing to say about this posting. */
        NOT_USED
    }

    public boolean passes() {
        return answer != Answer.NO && !hiddenBecauseNotStated();
    }

    /** The posting would come back with this filter in weak mode, if no other filter hides it. */
    public boolean hiddenBecauseNotStated() {
        return answer == Answer.UNKNOWN && strict;
    }
}
