package io.github.luigiiorio.jobfinder.analysis;

import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * What an ad says to who would move there for the job. The label, the filter and the page /jobs/relocation all ask here, so they always
 * show the same ads. The rule and its reasons are in docs/02-requirements.md ("Relocation").
 */
public enum Moving {

    /** The ad talks about moving there, or about a visa. "Work from anywhere" is not enough: it is another thing. */
    WELCOME,
    MUST_ALREADY_LIVE_THERE;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final String TO_MOVE = "(?:\\brelocat\\w*|\\bmov(?:e|ing) (?:to|here|there|abroad|countries)\\b|\\bvisas?\\b|(?<!\\bwork )(?<!\\bworking )\\bfrom abroad\\b"
            + "|\\binternational (?:candidates|applicants)\\b|\\bumzug\\w*|\\bumzieh\\w*|\\bdéménag\\w*|\\brelocali[sz]\\w*|\\breubica\\w*|\\btraslado\\b"
            + "|\\btrasferi(?:mento|rti|rsi)\\b|\\brelokac\\w*|\\bverhui[sz]\\w*)";
    private static final Pattern TALKS_ABOUT_MOVING = Pattern.compile(TO_MOVE, FLAGS);
    /** "For certain roles we can help with relocation", "may be eligible for relocation", "for relo positions only": perhaps not for this job. */
    private static final Pattern PERHAPS_NOT_THIS_JOB = Pattern.compile("\\bfor (?:certain|some|eligible|select|selected|specific|relo|relocation) (?:roles|positions|candidates)\\b"
            + "|\\bmay (?:also )?(?:include|be eligible for)\\b.*" + TO_MOVE + "|" + TO_MOVE + "(?:\\s+[\\w/-]+){0,3}\\s+may\\b", FLAGS);
    /** "We are able to offer visa sponsorship for this role, but do require that someone is based in Spain". */
    private static final Pattern OFFERED = Pattern.compile("\\b(?:offer|provide|help|support)\\w*\\s+(?:[\\w/-]+\\s+){0,3}?" + TO_MOVE, FLAGS);
    /** "We cannot sponsor visas", "not eligible for visa sponsorship", "no relocation", "relocation is not available". A "not" about something else does not count. */
    private static final Pattern NOT_OFFERED = Pattern.compile("\\b(?:no|without)\\s+(?:need to\\s+|(?:requir|need)ing\\s+)?" + TO_MOVE
            + "|(?:\\b(?:not|unable|cannot)|n['’]t)\\s+(?:\\w+\\s+){0,2}?(?:offer|provide|support|sponsor|cover|need|have|eligible)\\w*\\s+(?:[\\w/-]+\\s+){0,4}?" + TO_MOVE
            + "|(?:unable to|cannot|n['’]t)\\s+sponsor or take over sponsorship\\s+(?:\\w+\\s+){0,3}?" + TO_MOVE
            + "|" + TO_MOVE + "(?:\\s+[\\w/-]+){0,3}?\\s+(?:unavailable\\b|(?:(?:(?:is|are|will|can)\\s+)?not|cannot|(?:is|are|ca|wo)n['’]t)\\s+(?:be\\s+|currently\\s+)?"
            + "(?:available|possible|offer|provid|support|requir|need|includ|cover))", FLAGS);

    /**
     * @param residenceRequired as Claude read it, null if the ad does not say it
     * @param origin where that comes from, null if there is nothing
     * @return null if the ad says neither
     */
    public static Moving of(Boolean residenceRequired, Origin origin) {
        if (residenceRequired == null) {
            return null;
        }
        // Under the label there is the sentence of the ad: a guess of Claude has none, and one that names a place outside is never shown
        boolean welcome = origin != null && origin.source() == Origin.Source.STATED && !LocationFilter.namesOutsidePlace(origin.evidence())
                && welcomes(origin.evidence());
        // Who gets a visa does not live there yet, whatever Claude understood
        return welcome && (!residenceRequired || OFFERED.matcher(origin.evidence()).find()) ? WELCOME : residenceRequired ? MUST_ALREADY_LIVE_THERE : null;
    }

    static boolean welcomes(String sentence) {
        return TALKS_ABOUT_MOVING.matcher(sentence).find() && !PERHAPS_NOT_THIS_JOB.matcher(sentence).find() && !NOT_OFFERED.matcher(sentence).find();
    }
}
