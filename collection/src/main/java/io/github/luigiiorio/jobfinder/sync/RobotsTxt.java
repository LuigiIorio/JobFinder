package io.github.luigiiorio.jobfinder.sync;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What a site lets programs open (RFC 9309). The rules for JobFinder if there are any, otherwise the ones for everybody. */
final class RobotsTxt {

    static final String OUR_NAME = "JobFinder";

    private record Rule(boolean allow, String path, Pattern pattern) {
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
                    Rule rule = new Rule(field.equals("allow"), value, pattern(value));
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

    /** In a path "*" is anything, and "$" at the end is the end of the address. */
    private static Pattern pattern(String path) {
        boolean whole = path.endsWith("$");
        String start = whole ? path.substring(0, path.length() - 1) : path;
        StringBuilder regex = new StringBuilder();
        for (String part : start.split("\\*+", -1)) {
            regex.append(regex.isEmpty() ? "" : ".*").append(part.isEmpty() ? "(?:)" : Pattern.quote(part));
        }
        return Pattern.compile(regex + (whole ? "$" : ""));
    }

    /** The longest rule wins, and "allow" if two are as long. */
    boolean allows(String path) {
        Rule strongest = null;
        for (Rule rule : rules) {
            Matcher matcher = rule.pattern().matcher(path);
            if (matcher.lookingAt() && (strongest == null || rule.path().length() > strongest.path().length()
                    || rule.path().length() == strongest.path().length() && rule.allow())) {
                strongest = rule;
            }
        }
        return strongest == null || strongest.allow();
    }
}
