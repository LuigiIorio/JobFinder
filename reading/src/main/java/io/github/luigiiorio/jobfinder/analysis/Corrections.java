package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * The known mistakes of Claude that we can correct without asking it again. They hold for every new answer, and by command for the ads
 * already read (FactsCorrection). Only the clear cases: when in doubt the answer of Claude stays.
 */
final class Corrections {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** Then the two languages are a wish, or say how the company is: they are not what the candidate needs. */
    private static final Pattern NOT_ASKED = Pattern.compile("\\b(?:plus|advantage|bonus|nice|ideally|prefer\\w*|desirable|asset|beneficial|vorteil\\w*"
            + "|wünschenswert|idealerweise|gerne?|atout|souhait\\w*|appréci\\w*|deseable|valorable|preferibil\\w*|gradit\\w*|mile widzian\\w*|atut\\w*"
            + "|environment|teams?|company|culture|umgebung|umfeld|équipe|both|bilingual)\\b", FLAGS);
    private static final String LANGUAGE = "\\b(" + String.join("|", FilterChoices.LANGUAGES) + ")\\b";
    /** "Norwegian and/or English", "Ukrainian/Russian", but not the end of a longer list: "Dutch, French or English". */
    private static final Pattern ONE_OF_TWO = Pattern.compile("(?<!,\\s{0,3})" + LANGUAGE + "\\s*(?:\\band/or\\b|\\bor\\b|/)\\s*" + LANGUAGE, FLAGS);

    /** Help for who moves, or the wish to have people from elsewhere. */
    private static final String HELP = "(?:\\brelocat\\w*|\\bvisa (?:sponsorship|support)|\\bsponsor\\w*\\b.{0,30}\\bvisas?\\b|\\bfrom abroad\\b"
            + "|\\binternational (?:candidates|applicants)\\b|\\bwork permit support|\\bumzug\\w*|\\bumzieh\\w*)";
    private static final Pattern WELCOMES_WHO_MOVES = Pattern.compile(HELP, FLAGS);
    /** "Work from anywhere in the EU": who moves there can do the job. Not a perk of some weeks a year. */
    private static final Pattern FROM_ANYWHERE_IN_EUROPE = Pattern.compile("^(?!.*\\b(?:days|weeks|months)\\b).*(?:\\banywhere (?:in|within|across) (?:the )?(?:EU|EEA|Europe|European Union)\\b"
            + "|\\bfrom the (?:EU|European Union) region\\b)", FLAGS);
    /** "For certain roles we can help with relocation", "benefits may include relocation support", "relocation assistance may be provided". */
    private static final Pattern PERHAPS_NOT_THIS_JOB = Pattern.compile("\\bfor (?:certain|some|eligible|select|selected|specific) (?:roles|positions|candidates)\\b"
            + "|\\bmay (?:also )?(?:include|be eligible for)\\b.*" + HELP + "|" + HELP + "(?:\\s+[\\w/-]+){0,3}\\s+may\\b", FLAGS);
    /** "We are unable to sponsor visas", "relocation is not available". A "not" about something else does not count. */
    private static final Pattern NOT_OFFERED = Pattern.compile("(?:\\b(?:no|not|unable|cannot|without)|n['’]t)(?:\\s+[\\w/-]+){0,6}?\\s+" + HELP
            + "|" + HELP + "(?:\\s+[\\w/-]+){0,5}?\\s+(?:(?:is|are|can|will)\\s+(?:\\w+\\s+)?not\\b|(?:is|are)n['’]t\\b|cannot\\b|unavailable\\b)", FLAGS);
    /** "Mid/Senior", "[Medior/Senior]", "(Senior/Mid)", "Mid-Senior". Not "Senior/Mid-Market" and "Senior - Mid Market". */
    private static final String MID = "(?:mid(?:dle|[- ]?level)?|medior|intermediate)";
    private static final Pattern MID_OR_SENIOR = Pattern.compile("\\b(?:" + MID + "\\s*[-/]\\s*senior|senior\\s*[-/]\\s*" + MID + ")\\b(?!-|\\s+market\\b)", FLAGS);
    private static final Pattern JUNIOR_OR_MID = Pattern.compile("\\b(?:junior\\s*[-/]\\s*" + MID + "|" + MID + "\\s*[-/]\\s*junior)\\b(?!-)", FLAGS);
    private static final Pattern SENTENCES = Pattern.compile("[.!?](?=\\s)|\\n");

    private Corrections() {
    }

    /** @return the same facts, if there is nothing to correct */
    static Facts correct(Facts facts, JobText text) {
        Facts corrected = withoutGuessedResidence(LocationField.correct(facts, text));
        corrected = withoutGuessedRelocation(corrected, text);
        corrected = withTheLanguageOfTheAd(withTheOtherLanguage(corrected), text);
        return withBothLevelsOfTheTitle(corrected, text);
    }

    /**
     * "The job is remote only in Poland, so one must live there": who moves there can do it too. That one must already live there counts only
     * if the ad says it. It was the reason of 10 of the 11 ads where Claude inferred it, and all 10 were wrong (29 December 2026).
     */
    private static Facts withoutGuessedResidence(Facts facts) {
        Origin origin = facts.origins().get(Fact.RESIDENCE);
        boolean guessed = Boolean.TRUE.equals(facts.residenceRequired()) && origin != null && origin.source() == Origin.Source.INFERRED;
        return guessed ? facts.withoutResidence() : facts;
    }

    /**
     * "The job can be done from three countries, so one can move there", or a help that this job perhaps does not have: the ad does not
     * say that it is open to who moves. It was so in 4 of 100 ads (29 December 2026). From anywhere in Europe it is.
     */
    private static Facts withoutGuessedRelocation(Facts facts, JobText text) {
        Origin origin = facts.origins().get(Fact.RESIDENCE);
        if (!Boolean.FALSE.equals(facts.residenceRequired()) || origin == null || facts.countries().contains(AllowedCountries.ANYWHERE)) {
            return facts;
        }
        if (origin.source() == Origin.Source.STATED) {
            boolean perhaps = WELCOMES_WHO_MOVES.matcher(origin.evidence()).find() && PERHAPS_NOT_THIS_JOB.matcher(origin.evidence()).find();
            return perhaps ? facts.withoutResidence() : facts;
        }
        List<String> sentences = SENTENCES.splitAsStream(text.title() + "\n" + text.description()).map(String::strip).toList();
        if (sentences.stream().anyMatch(sentence -> FROM_ANYWHERE_IN_EUROPE.matcher(sentence).find())) {
            return facts;
        }
        List<String> aboutMoving = sentences.stream().filter(sentence -> WELCOMES_WHO_MOVES.matcher(sentence).find()).toList();
        boolean welcome = aboutMoving.stream()
                .anyMatch(sentence -> !PERHAPS_NOT_THIS_JOB.matcher(sentence).find() && !NOT_OFFERED.matcher(sentence).find());
        boolean perhaps = aboutMoving.stream().anyMatch(sentence -> PERHAPS_NOT_THIS_JOB.matcher(sentence).find());
        return !welcome && (perhaps || facts.countries().size() > 1) ? facts.withoutResidence() : facts;
    }

    /** "Norwegian and/or English": Claude sometimes gives only one of the two, and who speaks the other one loses the job. */
    private static Facts withTheOtherLanguage(Facts facts) {
        Origin origin = facts.origins().get(Fact.LANGUAGES);
        if (origin == null || origin.source() != Origin.Source.STATED || NOT_ASKED.matcher(origin.evidence()).find()) {
            return facts;
        }
        List<String> languages = new ArrayList<>(facts.requiredLanguages());
        Matcher choice = ONE_OF_TWO.matcher(origin.evidence());
        while (choice.find()) {
            String first = nameOf(choice.group(1));
            String second = nameOf(choice.group(2));
            if (languages.contains(first) != languages.contains(second)) {
                languages.add(languages.contains(first) ? second : first);
            }
        }
        return languages.size() == facts.requiredLanguages().size() ? facts : facts.withRequiredLanguages(languages);
    }

    /**
     * "Anglais courant" in an ad in French: Claude gives only English, the one language that the ad asks for. But who writes so takes French
     * for granted, and who speaks only English cannot do the job. It was so in 8 of the 2,459 ads of 30 December 2026.
     * Only if the ad asks for English in a sentence of its own.
     */
    private static Facts withTheLanguageOfTheAd(Facts facts, JobText text) {
        Origin origin = facts.origins().get(Fact.LANGUAGES);
        if (!facts.requiredLanguages().equals(List.of("English")) || origin == null || origin.source() != Origin.Source.STATED) {
            return facts;
        }
        return AdLanguage.takenForGranted(text).map(AdLanguage::inEnglish)
                .map(language -> facts.withRequiredLanguages(List.of(language, "English"),
                        new Origin(Origin.Source.INFERRED, "The ad asks for English and is written in " + language + ".")))
                .orElse(facts);
    }

    /**
     * "Mid/Senior Backend Engineer": the company looks for both, but Claude chooses one, and who looks for the other does not find the job.
     * 6 ads of 30 December 2026. If the level of Claude is none of the two, it stays.
     */
    private static Facts withBothLevelsOfTheTitle(Facts facts, JobText text) {
        if (facts.seniority() == null || facts.otherSeniority() != null) {
            return facts;
        }
        List<Seniority> both = MID_OR_SENIOR.matcher(text.title()).find() ? List.of(Seniority.MID, Seniority.SENIOR)
                : JUNIOR_OR_MID.matcher(text.title()).find() ? List.of(Seniority.JUNIOR, Seniority.MID) : List.of();
        return !both.contains(facts.seniority()) ? facts
                : facts.withDoubts(both.getFirst() == facts.seniority() ? both.getLast() : both.getFirst(), facts.unclear());
    }

    /** With the capital letter, as in the filters. */
    private static String nameOf(String language) {
        return FilterChoices.LANGUAGES.stream().filter(language::equalsIgnoreCase).findFirst().orElseThrow();
    }
}
