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
 * @param boardLocation the place in the words of the job board, that can be very long
 */
record JobCard(Long id, String title, String company, String url, String published, Age age, Freshness freshness,
               boolean textChanged, String place, String boardLocation, String years, String level, String programmingLanguages, String languages,
               String workMode, String relocation, String contract) {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** @param level not always the one of the ad: SameJob.level */
    static JobCard of(AnalyzedPosting posting, Seniority level, Freshness freshness, Instant now, ZoneId zone) {
        Analysis facts = posting.analysis();
        return new JobCard(posting.id(), CleanTitle.of(posting.title()), posting.company(), posting.url(),
                DATE.format(posting.publishedAt().atZone(zone)),
                Age.of(posting, now, zone),
                freshness,
                posting.status() == AnalysisStatus.WAITING,
                Words.place(facts),
                posting.boardLocation(),
                Words.years(facts),
                Words.of(level),
                Words.programmingLanguages(facts.getProgrammingLanguages()),
                Words.languages(facts),
                Words.workMode(posting.workMode()),
                Words.relocation(facts),
                Words.of(facts.getContractType()));
    }

    /** What decides if a job is for you, in one line of the list. What the ad does not say is not here, but in the ad. */
    public List<String> getInShort() {
        return Stream.of(level, years, languages, workMode).filter(Objects::nonNull).toList();
    }
}
