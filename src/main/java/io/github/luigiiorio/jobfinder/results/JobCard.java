package io.github.luigiiorio.jobfinder.results;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/**
 * What the results page shows about one posting, already in words. A null fact means that the ad does not say it.
 *
 * @param found       when the app found it, null if it was already there when its company was added
 * @param textChanged the facts are about an older text, and the new one is not analyzed yet
 * @param boardLocation the place in the words of the job board, that can be very long
 * @param techStack   only the first technologies of the ad
 * @param moreTechnologies how many others the ad has
 */
record JobCard(Long id, String title, String company, String url, String published, String found, Freshness freshness,
               boolean textChanged, String place, String boardLocation, String years, String level, String languages, String workMode,
               String relocation, String contract, List<String> techStack, int moreTechnologies) {

    private static final int MAX_TECHNOLOGIES = 6;

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** @param level not always the one of the ad: SameJob.level */
    static JobCard of(AnalyzedPosting posting, Seniority level, Freshness freshness, ZoneId zone) {
        Analysis facts = posting.analysis();
        return new JobCard(posting.id(), posting.title(), posting.company(), posting.url(),
                DATE.format(posting.publishedAt().atZone(zone)),
                posting.foundAfterFirstSync() ? DATE.format(posting.firstSeenAt().atZone(zone)) : null,
                freshness,
                posting.status() == AnalysisStatus.WAITING,
                Words.place(facts),
                posting.boardLocation(),
                Words.years(facts),
                Words.of(level),
                Words.languages(facts),
                Words.of(posting.workMode()),
                Words.relocation(facts),
                Words.of(facts.getContractType()),
                facts.getTechStack().stream().limit(MAX_TECHNOLOGIES).toList(),
                Math.max(0, facts.getTechStack().size() - MAX_TECHNOLOGIES));
    }
}
