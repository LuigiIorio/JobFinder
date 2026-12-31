package io.github.luigiiorio.jobfinder.city;

/** How far a name is from another one. */
final class Mistakes {

    private Mistakes() {
    }

    /** One letter changed, missing, too many, or two neighbours in the wrong order. */
    static boolean isOne(String written, String right) {
        int start = 0;
        int shorter = Math.min(written.length(), right.length());
        if (Math.abs(written.length() - right.length()) > 1) {
            return false;
        }
        while (start < shorter && written.charAt(start) == right.charAt(start)) {
            start++;
        }
        int end = 0;
        while (end < shorter - start && written.charAt(written.length() - 1 - end) == right.charAt(right.length() - 1 - end)) {
            end++;
        }
        int inWritten = written.length() - start - end;
        int inRight = right.length() - start - end;
        return inWritten + inRight > 0 && inWritten <= 1 && inRight <= 1
                || inWritten == 2 && inRight == 2 && written.charAt(start) == right.charAt(start + 1) && written.charAt(start + 1) == right.charAt(start);
    }
}
