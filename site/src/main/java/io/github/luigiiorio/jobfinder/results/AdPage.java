package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.posting.SafeHtml;
import io.github.luigiiorio.jobfinder.results.JobGroup.Place;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * An ad, next to the list or on a page of its own: the same block.
 *
 * @param card         the ad, with its own place
 * @param closed       the job is no longer on the company site
 * @param facts        the rows of the table, the same for everybody. The years are always there, also when the ad does not say them
 * @param notStated    the names of the other facts that the ad does not say
 * @param placesLeftOut the ad also names places where a visa is needed, and they are not shown
 * @param text         the ad as safe HTML
 * @param mark         what the visitor said about this job, null if nothing
 * @param similar      the application for another ad with the same company and title, null if there is none
 * @param places       next to the list, all the places of the job, each one with its buttons. Empty if there is only one
 * @param otherPlaces  on its own page, the places of the other ads for the same job
 */
record AdPage(JobCard card, boolean closed, List<AdFact> facts, List<String> notStated, boolean placesLeftOut, List<String> techStack,
              String text, MarkedJob mark, MarkedJob similar, List<Place> places, List<Place> otherPlaces) {

    private static final String YEARS = "Years";

    /**
     * @param levels not always the ones of the ad: SameJob.levels
     * @param card  the same ad, already in words
     */
    static AdPage of(Analysis analysis, AnalyzedPosting posting, List<Seniority> levels, JobCard card, MarkedJob mark, MarkedJob similar,
                     List<Place> places, List<Place> otherPlaces) {
        List<JobCard> ads = places.isEmpty() ? List.of(card) : places.stream().map(Place::ad).toList();
        // One line for each row of the table, in this order
        List<AdFact> facts = Stream.of(
                level(levels, analysis),
                fact(YEARS, JobCard::years, card, ads, analysis, Fact.MIN_YEARS),
                fact("Programming language", JobCard::programmingLanguages, card, ads, analysis, Fact.PROGRAMMING_LANGUAGES),
                fact(Words.LANGUAGES, JobCard::languages, card, ads, analysis, Fact.LANGUAGES),
                workMode(posting, card, ads, analysis),
                fact(Words.RELOCATION, JobCard::relocation, card, ads, analysis, Fact.RESIDENCE),
                fact("Contract", JobCard::contract, card, ads, analysis, Fact.CONTRACT_TYPE)).toList();
        return new AdPage(card, !analysis.getJobPosting().isOpen(),
                facts.stream().filter(fact -> fact.says() != null || fact.name().equals(YEARS)).toList(),
                facts.stream().filter(fact -> fact.says() == null && !fact.name().equals(YEARS)).map(fact -> fact.name().toLowerCase(Locale.ROOT)).toList(),
                Words.leavesOutPlaces(analysis), analysis.getTechStack(), SafeHtml.of(analysis.getJobPosting().getDescription()),
                mark, similar, places, otherPlaces);
    }

    public boolean isInManyPlaces() {
        return !places.isEmpty();
    }

    /** The places that can still be marked with one click. */
    public List<Long> notYet(Map<Long, MarkedJob> justMarked) {
        return places.stream().map(place -> place.ad().id()).filter(id -> justMarked == null || !justMarked.containsKey(id)).toList();
    }

    private static AdFact fact(String name, Function<JobCard, String> says, JobCard card, List<JobCard> ads, Analysis analysis, Fact fact) {
        boolean notClear = card.unclear().contains(name);
        boolean sameEverywhere = ads.stream().allMatch(ad -> Objects.equals(says.apply(ad), says.apply(card)) && ad.unclear().contains(name) == notClear);
        return sameEverywhere && notClear ? AdFact.notClear(name, fact, analysis.sidesOf(fact)) : sameEverywhere ? AdFact.of(name, says.apply(card), analysis.facts(), fact)
                : new AdFact(name, "Depends on the place", null, null, List.of()); // the answers are next to the places
    }

    private static AdFact level(List<Seniority> levels, Analysis analysis) {
        AdFact fact = AdFact.of("Level", Words.levels(levels), analysis.facts(), Fact.SENIORITY);
        return levels.equals(analysis.getLevels()) ? fact : fact.withNote("Estimated by AI, from the ads of the same job in its other places");
    }

    private static AdFact workMode(AnalyzedPosting posting, JobCard card, List<JobCard> ads, Analysis analysis) {
        AdFact fact = fact(Words.WORK_MODE, JobCard::workMode, card, ads, analysis, Fact.WORK_MODE);
        return posting.workModeOnlyOnTheBoard() && Objects.equals(fact.says(), card.workMode())
                ? fact.withNote("The company chose it on its job page, the text does not say it") : fact;
    }
}
