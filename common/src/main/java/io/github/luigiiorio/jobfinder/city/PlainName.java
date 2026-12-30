package io.github.luigiiorio.jobfinder.city;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The name of a place without what people write in different ways: capital letters, accents, hyphens. In any alphabet. */
public final class PlainName {

    /** Letters that are not a letter with an accent for Unicode, and the Greek s at the end of a word. */
    private static final Map<Character, String> LETTERS = Map.ofEntries(Map.entry('ß', "ss"), Map.entry('æ', "ae"), Map.entry('œ', "oe"),
            Map.entry('ø', "o"), Map.entry('đ', "d"), Map.entry('ð', "d"), Map.entry('þ', "th"), Map.entry('ł', "l"), Map.entry('ı', "i"),
            Map.entry('ħ', "h"), Map.entry('ς', "σ"));
    /** How they are written without the keys for them: "Duesseldorf", "Malmoe", "Aarhus". */
    private static final Map<Character, String> TWO_LETTERS = Map.of('ä', "ae", 'ö', "oe", 'ü', "ue", 'ø', "oe", 'å', "aa");

    /** "Frankfurt a. M.", "Freiburg i. Br.", "Garching b. München", "St. Gallen", "Boulogne s/ Mer". Longest first. */
    private static final Map<String, List<String>> SHORT = Map.ofEntries(Map.entry("a m", List.of("am main")), Map.entry("a main", List.of("am main")),
            Map.entry("i br", List.of("im breisgau")), Map.entry("a n", List.of("am neckar")), Map.entry("i", List.of("im", "in")), Map.entry("a ts", List.of("am taunus")), Map.entry("m to", List.of("monferrato")), Map.entry("tr", List.of("turnu")), Map.entry("pg", List.of("im pongau")), Map.entry("o", List.of("oder")), Map.entry("a rbge", List.of("am rubenberge")), Map.entry("h i", List.of("hendrik ido")), Map.entry("s n", List.of("sul naviglio")), Map.entry("i ts", List.of("im taunus")), Map.entry("fra", List.of("frontera")), Map.entry("a rhf", List.of("am rheinfall")), Map.entry("c mare", List.of("castellammare")),
            Map.entry("d g", List.of("del garda")), Map.entry("c", List.of("cesky", "ceska", "ceske")), Map.entry("n n", List.of("nad nisou")), Map.entry("n v", List.of("nad vahom")), Map.entry("n", List.of("nad")),
            Map.entry("t se", List.of("torinese")), Map.entry("m se", List.of("milanese")), Map.entry("f no", List.of("fiorentino")), Map.entry("maz", List.of("mazowiecki", "mazowiecka")),
            Map.entry("tryb", List.of("trybunalski")), Map.entry("sto", List.of("santo")), Map.entry("sta", List.of("santa")), Map.entry("sf", List.of("sfantu")), Map.entry("v n", List.of("vila nova de", "vila nova")),
            Map.entry("d", List.of("del")), Map.entry("kr", List.of("kralove")), Map.entry("val", List.of("valasske")), Map.entry("i b", List.of("im breisgau")), Map.entry("i u", List.of("im uechtland")), Map.entry("i ue", List.of("im uechtland")), Map.entry("a d", List.of("an der")),
            Map.entry("o d t", List.of("ob der tauber")), Map.entry("i d", List.of("in der")), Map.entry("b", List.of("bei")), Map.entry("a", List.of("am", "an der")),
            Map.entry("st", List.of("sankt", "saint", "sint", "san")), Map.entry("sankt", List.of("st")), Map.entry("saint", List.of("st")),
            Map.entry("fd", List.of("ferrand")), Map.entry("tg", List.of("targu")), Map.entry("rm", List.of("ramnicu")), Map.entry("u", List.of("unter")), Map.entry("i t", List.of("in tirol")),
            Map.entry("v d h", List.of("vor der hohe")), Map.entry("wlkp", List.of("wielkopolski", "wielkopolska")), Map.entry("p r", List.of("pod radhostem")), Map.entry("ste", List.of("sainte")), Map.entry("s", List.of("sur", "san", "sant", "santa", "santo", "sao")));
    /** Left out when it is the only difference: "Frankfurt/Main", "Boulogne-Mer". */
    private static final Set<String> SMALL_WORDS = Set.of("am", "an", "der", "den", "dem", "im", "in", "ob", "bei", "sur", "sous", "les", "aan", "op", "nad", "pod");

    private static final Map<String, String> REGIONS = Map.of("baden", "baden wurttemberg", "nrw", "north rhine westphalia", "nw", "north rhine westphalia", "bw", "baden wurttemberg", "nds", "lower saxony", "rlp", "rhineland palatinate",
            "mv", "mecklenburg vorpommern", "sh", "schleswig holstein", "westf", "north rhine westphalia", "westfalen", "north rhine westphalia");

    private static final Map<String, String> CANTONS = Map.ofEntries(Map.entry("ZH", "Zurich"), Map.entry("BE", "Bern"), Map.entry("LU", "Lucerne"), Map.entry("UR", "Uri"),
            Map.entry("SZ", "Schwyz"), Map.entry("OW", "Obwalden"), Map.entry("NW", "Nidwalden"), Map.entry("GL", "Glarus"), Map.entry("ZG", "Zug"), Map.entry("FR", "Fribourg"),
            Map.entry("SO", "Solothurn"), Map.entry("BS", "Basel-City"), Map.entry("BL", "Basel-Landschaft"), Map.entry("SH", "Schaffhausen"), Map.entry("AR", "Appenzell Ausserrhoden"),
            Map.entry("AI", "Appenzell Innerrhoden"), Map.entry("SG", "St. Gallen"), Map.entry("GR", "Graubünden"), Map.entry("AG", "Aargau"), Map.entry("TG", "Thurgau"),
            Map.entry("TI", "Ticino"), Map.entry("VD", "Vaud"), Map.entry("VS", "Valais"), Map.entry("NE", "Neuchâtel"), Map.entry("GE", "Geneva"), Map.entry("JU", "Jura"));
    private static final Pattern A_CANTON = Pattern.compile("(?<=\\S[ (,]{1,3})(" + String.join("|", CANTONS.keySet()) + ")(?!\\p{L})");

    private PlainName() {
    }

    /** "Stein AG" and "Zell (ZH)" as "Stein , Aargau" and "Zell (, Zurich)". */
    static String withTheCantons(String place) {
        return A_CANTON.matcher(place).replaceAll(canton -> ", " + CANTONS.get(canton.group()));
    }

    /** "Sant Cugat del Vallès" is "sant cugat del valles", "ΑΘΉΝΑ" is "αθηνα". */
    public static String of(String name) {
        return plain(name, LETTERS);
    }

    /** The other way to write it, "duesseldorf". The same as "of" if there is none. */
    static String withTwoLetters(String name) {
        StringBuilder text = new StringBuilder();
        for (char letter : Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).toCharArray()) {
            text.append(TWO_LETTERS.getOrDefault(letter, String.valueOf(letter)));
        }
        return of(text.toString());
    }

    private static String plain(String name, Map<Character, String> letters) {
        String text = Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFKD);
        StringBuilder plain = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); ) {
            int letter = text.codePointAt(i);
            i += Character.charCount(letter);
            int type = Character.getType(letter);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                continue;
            }
            if (!Character.isLetterOrDigit(letter)) {
                space = true;
                continue;
            }
            if (space && !plain.isEmpty()) {
                plain.append(' ');
            }
            space = false;
            String other = letter < 0x10000 ? letters.get((char) letter) : null;
            if (other == null) {
                plain.appendCodePoint(letter);
            } else {
                plain.append(other);
            }
        }
        return plain.toString();
    }

    /** "NRW", "Co. Mayo". */
    static String regionInFull(String plain) {
        return REGIONS.getOrDefault(plain, plain.replaceFirst("^(?:co|county) ", ""));
    }

    /** With the abbreviations written in full, one at a time. */
    static List<String> inFull(String plain) {
        Set<String> names = new LinkedHashSet<>();
        String around = " " + plain + " ";
        SHORT.forEach((abbreviation, words) -> {
            if (around.contains(" " + abbreviation + " ") && !plain.equals(abbreviation)) {
                words.forEach(word -> names.add(around.replaceFirst(" " + abbreviation + " ", " " + word + " ").strip()));
            }
        });
        return new ArrayList<>(names);
    }

    /** "frankfurt main". The same name if it has none, or if only one word would stay. */
    static String withoutSmallWords(String plain) {
        List<String> words = Arrays.stream(plain.split(" ")).filter(word -> !SMALL_WORDS.contains(word)).toList();
        return words.size() < 2 ? plain : words.stream().collect(Collectors.joining(" "));
    }
}
