package io.github.luigiiorio.jobfinder.posting;

import java.util.Set;

/**
 * Where an EU citizen can work without a visa: the EU, Norway, Iceland, Liechtenstein and Switzerland.
 * Not the UK: since Brexit it needs a visa.
 */
public final class AllowedCountries {

    /** ISO codes. */
    public static final Set<String> CODES = Set.of(
            "AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR", "HU", "IE", "IT", "LT",
            "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI", "SK", // the EU
            "NO", "IS", "LI", "CH");

    private AllowedCountries() {
    }
}
