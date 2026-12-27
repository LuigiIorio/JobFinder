package io.github.luigiiorio.jobfinder.results;

import java.util.List;

/**
 * Everything on the page of one posting.
 *
 * @param closed    the job is no longer on the company site
 * @param techStack all the technologies of the ad, the card has only the first ones
 * @param workModeOnlyOnTheBoard the text of the ad does not say the work mode, the company chose it on its job board
 * @param text      the ad as safe HTML
 */
record PostingPage(JobCard card, boolean closed, List<FilterRow> rows, List<String> techStack,
                   boolean workModeOnlyOnTheBoard, String text) {
}
