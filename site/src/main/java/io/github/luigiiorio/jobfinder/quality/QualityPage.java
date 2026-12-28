package io.github.luigiiorio.jobfinder.quality;

import java.math.BigDecimal;
import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.Origin;

/**
 * Everything on the page where I judge one ad.
 *
 * @param text    the ad as safe HTML
 * @param blind   Claude's answers are hidden, to see if they influence me
 * @param problem why there are no answers of Claude to show, null if there are, or if they are hidden
 * @param rows    empty if this ad cannot be judged yet
 * @param read    how many ads Claude has read, for dollars in total
 */
record QualityPage(int number, String title, String company, String location, String url, String text, boolean blind,
                   String problem, List<Row> rows, List<Step> steps, int read, BigDecimal dollars) {

    /** One question. All the fields of a row are confirmed together. */
    record Row(String question, String rule, List<Field> fields, Origin origin, boolean judged) {
    }

    /**
     * One fact to choose.
     *
     * @param several more than one answer is possible
     * @param chosen  what is chosen when the page opens: my answer, or else the one of Claude. Null if there is nothing yet
     * @param claude  the answer of Claude, null if there is none to show
     * @param choices the buttons
     * @param more    the id of the list with all the other answers, null if the buttons are enough
     */
    record Field(JudgedFact fact, String name, boolean several, List<String> chosen, List<String> claude, List<Choice> choices,
                 String more) {
    }

    record Choice(String value, String label) {
    }

    /** One of the ads in the bar at the top. */
    record Step(int number, String state, boolean blind) {
    }

    public int done() {
        return (int) steps.stream().filter(step -> step.state().equals("done")).count();
    }

    /** Nothing left to judge, until Claude reads other ads. */
    public boolean finished() {
        return read > 0 && done() >= read;
    }
}
