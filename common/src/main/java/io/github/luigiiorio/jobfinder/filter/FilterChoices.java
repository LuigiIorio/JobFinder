package io.github.luigiiorio.jobfinder.filter;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/** What the user can choose from in the filters. */
public record FilterChoices(List<Country> countries, List<String> languages) {

    /** English names, like the ones the analysis saves. */
    public static final List<String> LANGUAGES = List.of("Bulgarian", "Catalan", "Croatian", "Czech", "Danish", "Dutch", "English",
            "Estonian", "Finnish", "French", "German", "Greek", "Hungarian", "Icelandic", "Italian", "Latvian", "Lithuanian",
            "Norwegian", "Polish", "Portuguese", "Romanian", "Russian", "Slovak", "Slovenian", "Spanish", "Swedish",
            "Ukrainian");

    /** Always in sight. The others are in a menu, because a long list of languages is hard to read. */
    private static final List<String> MAIN_LANGUAGES = List.of("English", "German", "French", "Spanish", "Italian", "Dutch");

    public record Country(String code, String name, List<String> cities) {
    }

    public static FilterChoices all() {
        Map<String, List<String>> cities = Cities.all();
        return new FilterChoices(AllowedCountries.CODES.stream()
                .map(code -> new Country(code, AllowedCountries.nameOf(code), cities.getOrDefault(code, List.of())))
                .sorted(Comparator.comparing(Country::name)).toList(), LANGUAGES);
    }

    public List<String> mainLanguages() {
        return MAIN_LANGUAGES;
    }

    public List<String> otherLanguages() {
        return languages.stream().filter(language -> !MAIN_LANGUAGES.contains(language)).toList();
    }
}
