package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.company.Scanned;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The line of the home page that says how much the app works, with the numbers of the last syncs. */
@Component
class ScanLine {

    private final CompanyRepository companies;
    private final int syncsPerDay;

    ScanLine(CompanyRepository companies, @Value("${jobfinder.sync.times}") List<String> syncTimes) {
        this.companies = companies;
        this.syncsPerDay = syncTimes.size();
    }

    /** "12,000+ openings from 150+ tech companies, scanned twice a day". Null before the first sync. */
    String inWords() {
        Scanned scanned = companies.countScanned();
        if (scanned.openings() == null || scanned.openings() == 0) {
            return null;
        }
        String often = switch (syncsPerDay) {
            case 1 -> "every day";
            case 2 -> "twice a day";
            default -> syncsPerDay + " times a day";
        };
        return atLeast(scanned.openings()) + " openings from " + atLeast(scanned.companies()) + " tech companies, scanned " + often;
    }

    /** Rounded down, so it never says more than the truth: 12,874 is "12,000+", 154 is "150+", 7 is "7". */
    static String atLeast(long number) {
        long step = number >= 1000 ? 1000 : number >= 10 ? 10 : 1;
        return String.format(Locale.ENGLISH, "%,d", number / step * step) + (step == 1 ? "" : "+");
    }
}
