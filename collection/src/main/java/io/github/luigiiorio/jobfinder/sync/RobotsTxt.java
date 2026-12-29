package io.github.luigiiorio.jobfinder.sync;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What a site lets programs open (RFC 9309). The rules for JobFinder if there are any, otherwise the ones for everybody. */
final class RobotsTxt {

    static final String OUR_NAME = "JobFinder";

    private record Rule(boolean allow, String path) {
    }

    private final List<Rule> rules;

    private RobotsTxt(List<Rule> rules) {
        this.rules = rules;
    }

    static RobotsTxt of(String text) {
        List<Rule> forUs = new ArrayList<>();
        List<Rule> forEverybody = new ArrayList<>();
        boolean namesUs = false;
        boolean us = false;
        boolean everybody = false;
        boolean inNames = false;
        for (String line : text.split("\\R")) {
            String[] parts = line.replaceFirst("#.*", "").split(":", 2);
            if (parts.length < 2) {
                continue;
            }
            String field = parts[0].replace("\uFEFF", "").strip().toLowerCase(Locale.ROOT);
            String value = parts[1].strip();
            if (field.equals("user-agent")) {
                if (!inNames) { // several names can share the same rules
                    us = false;
                    everybody = false;
                }
                inNames = true;
                us |= value.equalsIgnoreCase(OUR_NAME);
                everybody |= value.equals("*");
                namesUs |= us;
            } else if (field.equals("allow") || field.equals("disallow")) {
                inNames = false;
                if (!value.isEmpty()) { // an empty "Disallow" forbids nothing
                    Rule rule = new Rule(field.equals("allow"), value);
                    if (us) {
                        forUs.add(rule);
                    }
                    if (everybody) {
                        forEverybody.add(rule);
                    }
                }
            }
        }
        return new RobotsTxt(namesUs ? forUs : forEverybody);
    }

    /**
     * In a rule "*" is anything, and "$" at the end is the end of the address. The pieces between the stars are looked for one after the
     * other, and not with a regular expression: the text comes from another site, and with many stars it could take minutes.
     */
    private static boolean matches(String rule, String path) {
        boolean whole = rule.endsWith("$");
        String[] pieces = (whole ? rule.substring(0, rule.length() - 1) : rule).split("\\*", -1);
        if (!path.startsWith(pieces[0])) {
            return false;
        }
        int end = pieces[0].length();
        for (int i = 1; i < pieces.length; i++) {
            boolean lastOfAll = whole && i == pieces.length - 1;
            int start = lastOfAll ? path.length() - pieces[i].length() : path.indexOf(pieces[i], end);
            if (start < end || !path.startsWith(pieces[i], start)) {
                return false;
            }
            end = start + pieces[i].length();
        }
        return !whole || end == path.length();
    }

    /** The longest rule wins, and "allow" if two are as long. */
    boolean allows(String path) {
        Rule strongest = null;
        for (Rule rule : rules) {
            if (matches(rule.path(), path) && (strongest == null || rule.path().length() > strongest.path().length()
                    || rule.path().length() == strongest.path().length() && rule.allow())) {
                strongest = rule;
            }
        }
        return strongest == null || strongest.allow();
    }
}
