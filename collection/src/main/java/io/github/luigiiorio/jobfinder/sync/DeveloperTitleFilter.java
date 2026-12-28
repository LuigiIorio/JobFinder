package io.github.luigiiorio.jobfinder.sync;

import java.util.regex.Pattern;

/**
 * Cheap check on the title: does it look like a software developer role?
 * It is wide on purpose: when in doubt the posting passes, because the analysis checks the full text later.
 */
final class DeveloperTitleFilter {

    private static final int FLAGS =
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    /** One match is enough to let the posting in. */
    private static final Pattern DEVELOPER = Pattern.compile(String.join("|",
            "engineer", "developer", "programmer", "software", "architect",
            "back[- ]?end", "front[- ]?end", "full[- ]?stack", "devops",
            "\\b(sre|sde|sdet)\\b", "tech(nical)? lead", "member of technical staff",
            "\\b(java|kotlin|python|golang|android|ios)\\b"), FLAGS);

    /** Whole phrases, not single words: "Backend Engineer, Sales Tools" must pass. */
    private static final Pattern NOT_DEVELOPER = Pattern.compile(
            "\\b(pre-?)?sales engineer|\\bsolutions? engineer|\\bbusiness developer", FLAGS);

    private DeveloperTitleFilter() {
    }

    static boolean matches(String title) {
        return DEVELOPER.matcher(title).find() && !NOT_DEVELOPER.matcher(title).find();
    }
}
