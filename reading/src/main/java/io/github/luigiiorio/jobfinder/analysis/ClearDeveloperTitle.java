package io.github.luigiiorio.jobfinder.analysis;

import java.util.regex.Pattern;

/**
 * Stricter than the title filter of the sync, which lets generic titles in: only titles that are surely developer jobs.
 * It chooses which postings to read first when we pay for a few of them, it never drops a posting.
 */
final class ClearDeveloperTitle {

    private static final int FLAGS =
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final Pattern DEVELOPER = Pattern.compile(
            "\\b(software|back[- ]?end|front[- ]?end|full[- ]?stack|web|mobile|android|ios|java|kotlin|python|golang)\\b"
                    + ".*\\b(engineer|developer|programmer)", FLAGS);

    private static final Pattern OTHER_JOB = Pattern.compile(
            "\\b(manager|director|head of|architect|asic|fpga|hardware|working student|intern|internship|in test)\\b", FLAGS);

    private ClearDeveloperTitle() {
    }

    static boolean matches(String title) {
        return DEVELOPER.matcher(title).find() && !OTHER_JOB.matcher(title).find();
    }
}
