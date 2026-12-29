package io.github.luigiiorio.jobfinder.sync;

import java.util.Locale;

import io.github.luigiiorio.jobfinder.company.AtsType;

/** A company on a job board. Capital letters make no difference in the addresses. */
record CompanyAddress(AtsType type, String slug) {

    static CompanyAddress of(AtsType type, String slug) {
        return new CompanyAddress(type, slug.strip().toLowerCase(Locale.ROOT));
    }

    /** The lists are written by others: what cannot be the name of a page is not asked, and does not end in the migration. */
    boolean isValid() {
        return slug.matches("[\\w.%+ -]{2,60}");
    }
}
