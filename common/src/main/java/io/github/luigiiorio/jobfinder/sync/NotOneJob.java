package io.github.luigiiorio.jobfinder.sync;

import java.util.regex.Pattern;

/**
 * Ads that collect CVs for the future: "Join our Software Engineer Talent Network", "Open Application". Nobody is hired for them now, so
 * they are not shown and nobody pays to have them read. Not every "network" is one of them: "Software Engineer, Network" is a job.
 */
public final class NotOneJob {

    private static final Pattern TITLE = Pattern.compile("\\btalent[ -](pool|community|pipeline)\\b|^\\W*(\\w+ )?talent network\\b|\\bjoin (our|the)\\b.*\\bnetwork\\b"
            + "|\\b(open|general|speculative|spontaneous|unsolicited) application\\b(?! (platform|framework|server|develop))"
            + "|\\bcandidature (libre|spontan)|\\binitiativbewerbung|\\bexpressions? of interest\\b|\\bregister your interest\\b"
            + "|\\bfuture\\b.{0,40}\\b(opportunit(y|ies)|roles?|positions?|openings?)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private NotOneJob() {
    }

    public static boolean matches(String title) {
        return TITLE.matcher(title).find();
    }
}
