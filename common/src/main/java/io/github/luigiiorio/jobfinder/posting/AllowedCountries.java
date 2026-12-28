package io.github.luigiiorio.jobfinder.posting;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Where an EU citizen can work without a visa: the EU, Norway, Iceland, Liechtenstein and Switzerland.
 * Not the UK: since Brexit it needs a visa.
 */
public final class AllowedCountries {

    /** Not a country: the job can be done from any allowed country. */
    public static final String ANYWHERE = "EU";

    /** ISO codes. */
    public static final Set<String> CODES = Set.of(
            "AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR", "HU", "IE", "IT", "LT",
            "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI", "SK", // the EU
            "NO", "IS", "LI", "CH");

    private AllowedCountries() {
    }

    /** "DE" -> "Germany" */
    public static String nameOf(String code) {
        return code.equals(ANYWHERE) ? "anywhere in the EU" : Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
    }

    /** True if the job can be done only in other countries. No countries means that the place is unknown, not outside. */
    public static boolean isOutside(List<String> countries) {
        return !countries.isEmpty()
                && countries.stream().noneMatch(AllowedCountries::isAllowed);
    }

    public static boolean isAllowed(String country) {
        return country.equals(ANYWHERE) || CODES.contains(country);
    }
}
