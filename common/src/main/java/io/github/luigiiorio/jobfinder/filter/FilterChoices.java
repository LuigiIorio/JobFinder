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

    public record Country(String code, String name, List<String> cities) {
    }

    public static FilterChoices all() {
        Map<String, List<String>> cities = Cities.all();
        return new FilterChoices(AllowedCountries.CODES.stream()
                .map(code -> new Country(code, AllowedCountries.nameOf(code), cities.getOrDefault(code, List.of())))
                .sorted(Comparator.comparing(Country::name)).toList(), LANGUAGES);
    }
}
