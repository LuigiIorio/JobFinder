package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * Everything on the page of one posting.
 *
 * @param closed    the job is no longer on the company site
 * @param techStack all the technologies of the ad, the card has only the first ones
 * @param workModeOnlyOnTheBoard the text of the ad does not say the work mode, the company chose it on its job board
 * @param text      the ad as safe HTML
 * @param mark      what the visitor said about this job, null if nothing
 * @param similar   the application for another ad with the same company and title, null if there is none
 */
record PostingPage(JobCard card, boolean closed, List<FilterRow> rows, List<String> techStack,
                   boolean workModeOnlyOnTheBoard, String text, MarkedJob mark, MarkedJob similar) {

    /** Without filters there is nothing to compare: the page only says what is in the ad. */
    public boolean isCompared() {
        return rows.stream().anyMatch(row -> row.answer() != Answer.NOT_USED);
    }
}
