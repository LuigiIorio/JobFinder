package io.github.luigiiorio.jobfinder.results;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;

/**
 * One card of the results page: a job, in one place or in many. Every place is an ad of its own, with its link and its marks.
 *
 * @param card    what is true in every place. A fact that is not the same everywhere is null here, and is on the rows
 * @param places  one for each ad, in alphabetical order
 * @param similar the application for another ad with the same company and title, null if none
 */
record JobGroup(JobCard card, List<Place> places, MarkedJob similar) {

    /**
     * @param name        where, as a person would say it
     * @param differences the facts that are not the same in the other places
     */
    record Place(JobCard ad, String name, List<String> differences) {
    }

    /** @param ads not empty, all of the same job */
    static JobGroup of(List<JobCard> ads, MarkedJob similar) {
        if (ads.size() == 1) {
            JobCard only = ads.getFirst();
            return new JobGroup(only, List.of(new Place(only, only.place(), List.of())), similar);
        }
        List<Place> places = ads.stream()
                .map(ad -> new Place(ad, nameOf(ad, ads), differences(ad, ads)))
                .sorted(Comparator.comparing(Place::name))
                .toList();
        JobCard first = places.getFirst().ad();
        // The AI can miss some technologies in one of the ads
        JobCard longest = Collections.max(ads, Comparator.comparingInt(ad -> ad.techStack().size() + ad.moreTechnologies()));
        JobCard card = new JobCard(first.id(), first.title(), first.company(), first.url(),
                shared(ads, JobCard::published), shared(ads, JobCard::found), first.freshness(), false, places.size() + " places", null,
                shared(ads, JobCard::years), shared(ads, JobCard::level), shared(ads, JobCard::languages),
                shared(ads, JobCard::workMode), shared(ads, JobCard::relocation), shared(ads, JobCard::contract),
                longest.techStack(), longest.moreTechnologies());
        return new JobGroup(card, places, similar);
    }

    public boolean isInManyPlaces() {
        return places.size() > 1;
    }

    /** Some ads name all the places of the job: then only the job board says which one is this. */
    private static String nameOf(JobCard ad, List<JobCard> ads) {
        boolean repeated = ads.stream().filter(other -> Objects.equals(other.place(), ad.place())).count() > 1;
        return repeated && ad.boardLocation() != null && !ad.boardLocation().isBlank() ? ad.boardLocation() : ad.place();
    }

    private static List<String> differences(JobCard ad, List<JobCard> ads) {
        List<String> differences = new ArrayList<>();
        addIfDifferent(differences, "%s of experience", ad, ads, JobCard::years);
        addIfDifferent(differences, "%s", ad, ads, JobCard::level);
        addIfDifferent(differences, "%s", ad, ads, JobCard::languages);
        addIfDifferent(differences, "%s", ad, ads, JobCard::workMode);
        addIfDifferent(differences, "Relocation: %s", ad, ads, JobCard::relocation);
        addIfDifferent(differences, "%s", ad, ads, JobCard::contract);
        addIfDifferent(differences, "Published %s", ad, ads, JobCard::published);
        return differences;
    }

    private static void addIfDifferent(List<String> differences, String words, JobCard ad, List<JobCard> ads, Function<JobCard, String> fact) {
        if (fact.apply(ad) != null && shared(ads, fact) == null) {
            differences.add(words.formatted(fact.apply(ad)));
        }
    }

    /** Null if it is not the same in every ad. */
    private static String shared(List<JobCard> ads, Function<JobCard, String> fact) {
        String first = fact.apply(ads.getFirst());
        return ads.stream().allMatch(ad -> Objects.equals(fact.apply(ad), first)) ? first : null;
    }
}
