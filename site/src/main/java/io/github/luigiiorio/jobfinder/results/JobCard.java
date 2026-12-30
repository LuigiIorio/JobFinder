package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/**
 * What the results page shows about one posting, already in words. A null fact means that the ad does not say it.
 *
 * @param title       without "(m/f/d)" and the like (CleanTitle)
 * @param textChanged the facts are about an older text, and the new one is not analyzed yet
 * @param unclear     the names of the facts about which the ad contradicts itself. They are null, like the ones it does not say
 * @param boardLocation the place in the words of the job board, that can be very long
 */
record JobCard(Long id, String title, String company, String url, String published, Age age, Freshness freshness,
               boolean textChanged, String place, String boardLocation, String years, String level, String programmingLanguages, String languages,
               String workMode, String relocation, String contract, List<String> unclear) {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** @param levels not always the ones of the ad: SameJob.levels */
    static JobCard of(AnalyzedPosting posting, List<Seniority> levels, Freshness freshness, Instant now, ZoneId zone) {
        Analysis facts = posting.analysis();
        return new JobCard(posting.id(), CleanTitle.of(posting.title()), posting.company(), posting.url(),
                DATE.format(posting.publishedAt().atZone(zone)),
                Age.of(posting, now, zone),
                freshness,
                posting.status() == AnalysisStatus.WAITING,
                Words.place(facts),
                posting.boardLocation(),
                Words.years(facts),
                Words.levels(levels),
                Words.programmingLanguages(facts.getProgrammingLanguages()),
                Words.languages(facts),
                Words.workMode(posting.workMode()),
                Words.relocation(posting.moving()),
                Words.of(facts.getContractType()),
                Words.unclear(facts));
    }

    /** What decides if a job is for you, in one line of the list. What the ad does not say is not here, but in the ad. */
    public List<String> getInShort() {
        return Stream.of(level, years, languages, workMode).filter(Objects::nonNull).toList();
    }

    /** The label of the relocation has two colors: one is good news, the other says who cannot apply. */
    public boolean isRelocationWelcome() {
        return Words.RELOCATION_WELCOME.equals(relocation);
    }

    /** Where the ad contradicts itself, in the same line: "Work mode not clear". */
    public List<String> getNotClear() {
        return unclear.stream().map(fact -> fact + " not clear").toList();
    }
}
