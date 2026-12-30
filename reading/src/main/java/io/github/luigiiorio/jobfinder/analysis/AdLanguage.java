package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The language an ad is written in, found by its small words. Only the languages of the real ads that forget to ask for their own
 * language: who writes in French that English is needed takes French for granted.
 */
enum AdLanguage {

    FRENCH("French", Set.of("et", "les", "des", "une", "pour", "dans", "avec", "vous", "nous", "est", "sur", "du"),
            // "Leader français" is not the language
            "(?<!\\bleader |\\bgroupe |\\bmarché )\\bfrançais\\b|\\blangue française\\b|\\bfrancophones?\\b|\\bfrench\\b|\\blangues? de travail\\b"),
    GERMAN("German", Set.of("und", "der", "die", "das", "mit", "für", "wir", "du", "ist", "eine", "auf", "den"),
            // "Unsere Unternehmenssprache ist Englisch": then nothing is taken for granted
            "\\bdeutsch\\b|\\bdeutsch(?:kenntnis|sprach)\\w*|\\bdeutsche[nr]? sprache\\b|\\bgerman\\b|\\b(?:unternehmens|arbeits|firmen|team)sprache\\b"),
    SPANISH("Spanish", Set.of("y", "los", "las", "una", "para", "con", "que", "del", "por", "más", "como", "nuestro"),
            "\\b(?:español|castellano|spanish)\\b|\\b(?:lengua|idioma) (?:española|de trabajo)\\b");

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    /** They share small words with the three above: "du" is Danish too, and "para" Portuguese. Without them a Danish ad seems French. */
    private static final List<Set<String>> OTHERS = List.of(
            // English
            Set.of("the", "and", "of", "to", "with", "you", "our", "for", "is", "we", "your", "are"),
            // Danish, Norwegian and Swedish
            Set.of("og", "och", "er", "är", "på", "til", "till", "med", "vi", "som", "det", "av", "af", "for", "för", "har", "att", "ikke", "inte"),
            // Italian
            Set.of("di", "che", "per", "il", "della", "delle", "dei", "nel", "sono", "gli", "alla", "un", "una", "con"),
            // Portuguese
            Set.of("e", "com", "em", "da", "do", "dos", "uma", "os", "não", "na", "seu", "que", "para"),
            // Catalan
            Set.of("i", "amb", "els", "les", "dels", "per", "és", "la", "una", "que", "al", "nostre"),
            // Dutch
            Set.of("het", "een", "van", "voor", "je", "wij", "met", "zijn", "op", "ons", "aan", "en"));
    private static final Pattern NOT_LETTERS = Pattern.compile("[^\\p{L}]+");
    /** In an ad in one of these languages they are 9% of the words or more. */
    private static final double ENOUGH = 0.08;
    /** Many ads have some lines on the company in English. Written twice, once in each language, they are for who knows one of the two. */
    private static final double MOST = 1.5;

    private final String name;
    private final Set<String> words;
    private final Pattern spokenOf;

    AdLanguage(String name, Set<String> words, String spokenOf) {
        this.name = name;
        this.words = words;
        this.spokenOf = Pattern.compile(spokenOf, FLAGS);
    }

    /** The English name, like in the facts. */
    String inEnglish() {
        return name;
    }

    /**
     * The language of the ad, if the ad takes it for granted. Empty if the ad speaks of it ("Deutsch von Vorteil"), and if it is also
     * written in English.
     */
    static Optional<AdLanguage> takenForGranted(JobText text) {
        List<String> all = NOT_LETTERS.splitAsStream(text.description().toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
        String ad = text.title() + "\n" + text.description();
        return List.of(values()).stream()
                .filter(language -> language.wins(all))
                .filter(language -> !language.spokenOf.matcher(ad).find())
                .findFirst();
    }

    private boolean wins(List<String> all) {
        double others = Stream.concat(OTHERS.stream(), Stream.of(values()).filter(other -> other != this).map(other -> other.words))
                .mapToDouble(words -> share(all, words)).max().orElseThrow();
        return share(all, words) >= Math.max(ENOUGH, MOST * others);
    }

    private static double share(List<String> all, Set<String> words) {
        return all.isEmpty() ? 0 : (double) all.stream().filter(words::contains).count() / all.size();
    }
}
