package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.filter.ChosenCity;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Question;
import io.github.luigiiorio.jobfinder.results.JobGroup.Place;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.results.ResultsPage.InTheCity;
import io.github.luigiiorio.jobfinder.results.ResultsPage.Unsure;
import io.github.luigiiorio.jobfinder.sync.NotOneJob;
import io.github.luigiiorio.jobfinder.sync.SyncSchedule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Chooses which postings to show with the filters of the visitor, and prepares the pages. */
@Service
class ResultsService {

    /** A sync takes a few minutes: until then its companies are not late. */
    private static final Duration TIME_TO_SYNC = Duration.ofHours(1);
    private static final int JOBS_IN_A_PAGE = 25;
    /** For who has no marks. Few, because each one can have all the jobs. */
    private static final int LISTS_KEPT = 30;

    private final AnalysisRepository analysisRepository;
    private final SyncSchedule syncSchedule;
    private final ZoneId zone;
    private final Duration keptFor;

    private OpenJobs openJobs;
    /** Which data the open jobs come from. */
    private String version;
    private Instant lookAgainAt;
    /** The open jobs that were counted for jobsOfTheListPages. */
    private OpenJobs countedJobs;
    private Map<String, Long> jobsOfTheListPages;
    /** The same for openCities. */
    private OpenJobs jobsOfTheCities;
    private List<OpenCity> openCities;
    /** Not the lock of openJobs: every page needs that one, and would wait for the count. */
    private final Object counting = new Object();

    ResultsService(AnalysisRepository analysisRepository, SyncSchedule syncSchedule,
                   @Value("${jobfinder.sync.zone}") String zone,
                   @Value("${jobfinder.list.kept-for}") Duration keptFor) {
        this.analysisRepository = analysisRepository;
        this.syncSchedule = syncSchedule;
        this.zone = ZoneId.of(zone);
        this.keptFor = keptFor;
    }

    /**
     * One page of the list, with one of its ads open. The page after the last one is the last one: the jobs can be fewer than a
     * moment ago.
     *
     * @param marks      the marked jobs are left out: they are on their own page
     * @param opened     the ad to open, null for the first one. The page is the one that has it. If it is not in the list, because of the
     *                   filters or of a mark, it opens anyway
     * @param justMarked the jobs marked with the last click, one or all the places of a job. The page is the one that has them, and
     *                   the next job opens
     */
    ResultsPage page(Instant now, ListAddress asked, FilterSettings filters, Marks marks, Long opened, List<Long> justMarked) {
        Map<Long, MarkedJob> lastClick = justMarked.stream().map(marks::of).filter(Objects::nonNull)
                .collect(Collectors.toMap(MarkedJob::id, Function.identity(), (first, again) -> first));
        List<JobToShow> all = jobsFor(now, asked, filters, marks, lastClick);
        int sure = (int) all.stream().filter(JobToShow::isSure).count();
        List<JobToShow> jobs = asked.more() ? all : all.subList(0, sure);

        int chosen = lastClick.isEmpty() ? indexOf(opened, jobs) : indexOf(justMarked.getFirst(), jobs);
        int pages = Math.max(1, Math.ceilDiv(jobs.size(), JOBS_IN_A_PAGE));
        int number = chosen >= 0 ? chosen / JOBS_IN_A_PAGE + 1 : Math.clamp(asked.number(), 1, pages);
        int first = (number - 1) * JOBS_IN_A_PAGE;
        List<JobToShow> inThePage = jobs.stream().skip(first).limit(JOBS_IN_A_PAGE).toList();

        Optional<AdPage> open = Optional.ofNullable(opened).flatMap(id -> ad(id, now, asked, filters, marks))
                .or(() -> toOpen(inThePage, lastClick.keySet()).flatMap(job -> ad(job, firstAd(job, lastClick.keySet(), now), now, marks)));
        return new ResultsPage(asked.page(number), filters, inThePage.stream().map(job -> card(job, now)).toList(), pages,
                count(all.subList(0, sure), lastClick), inTheCity(all.subList(0, sure), filters, lastClick), updatedToday(now), unsure(all.subList(sure, all.size()), asked, sure, first, lastClick),
                open.orElse(null), lastClick);
    }

    /** How many jobs pass, the same number as at the top of the list. */
    long count(Instant now, FilterSettings filters, Marks marks) {
        return jobsFor(now, new ListAddress(null, null, null, filters), filters, marks, Map.of()).stream().filter(JobToShow::isSure).count();
    }

    /** By the address of the page. Counted once for everybody and kept as long as the open jobs: each number looks at all of them. */
    Map<String, Long> jobsOfTheListPages() {
        synchronized (counting) {
            OpenJobs now = openJobs();
            if (countedJobs != now) {
                jobsOfTheListPages = Stream.concat(ListPage.CITIES.stream(), ListPage.OTHERS.stream())
                        .collect(Collectors.toUnmodifiableMap(ListPage::address, page -> count(Instant.now(), page.filters(), Marks.NONE)));
                countedJobs = now;
            }
            return jobsOfTheListPages;
        }
    }

    /** The cities where a visitor finds a job today, the ones with the most jobs first. The same for everybody, like the count above. */
    List<OpenCity> openCities() {
        synchronized (counting) {
            OpenJobs now = openJobs();
            if (jobsOfTheCities != now) {
                openCities = openCities(now.all());
                jobsOfTheCities = now;
            }
            return openCities;
        }
    }

    private static List<OpenCity> openCities(List<OpenJob> jobs) {
        Map<City, Long> times = jobs.stream().flatMap(job -> job.ads().stream().flatMap(ad -> ad.places().cities().stream()).distinct())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return times.keySet().stream().sorted(Comparator.comparing((City city) -> -times.get(city)).thenComparing(City::name).thenComparing(City::id))
                .map(city -> new OpenCity(ChosenCity.keyOf(city), ChosenCity.inFull(city))).toList();
    }

    /** @param sure how many jobs come before them. firstInThePage: the number of the first card of the page, in the whole list */
    private static Unsure unsure(List<JobToShow> jobs, ListAddress asked, int sure, int firstInThePage, Map<Long, MarkedJob> lastClick) {
        if (jobs.isEmpty()) {
            return null;
        }
        int firstCard = Math.max(sure, firstInThePage) - firstInThePage;
        return new Unsure(count(jobs, lastClick), Question.inWords(jobs.stream().flatMap(job -> job.unanswered().stream()).collect(Collectors.toSet())),
                asked.page(sure / JOBS_IN_A_PAGE + 1), firstCard < JOBS_IN_A_PAGE ? firstCard : -1);
    }

    /** Null if no city is chosen, or if the number of all the jobs says enough. */
    private static InTheCity inTheCity(List<JobToShow> jobs, FilterSettings filters, Map<Long, MarkedJob> lastClick) {
        if (filters.cities().isEmpty() || filters.workModes().equals(List.of(WorkMode.REMOTE))) {
            return null;
        }
        long there = count(jobs.stream().filter(JobToShow::inTheCity).toList(), lastClick);
        long remote = count(jobs, lastClick) - there;
        return remote == 0 ? null : new InTheCity(filters.cities().size() == 1 ? filters.placesInWords() : "these cities", there, remote);
    }

    private static long count(List<JobToShow> jobs, Map<Long, MarkedJob> lastClick) {
        return jobs.stream().filter(job -> !job.isOnly(lastClick.keySet())).count();
    }

    /** The ad next to the list. Empty if it does not exist or was never analyzed. */
    Optional<AdPage> ad(Long id, Instant now, ListAddress list, FilterSettings filters, Marks marks) {
        // Only its job is compared with the filters: with thousands of jobs, all of them took much longer than the ad itself
        return openJob(id).map(job -> toShow(job, now, list, filters, marks, Map.of()))
                .filter(job -> list.more() || job.isSure())
                .filter(job -> job.ads().stream().anyMatch(ad -> ad.id().equals(id)))
                .map(job -> ad(job, id, now, marks)).orElseGet(() -> ad(id, now, marks));
    }

    /** The ad on a page of its own. Empty if it does not exist or was never analyzed. */
    Optional<AdPage> ad(Long id, Instant now, Marks marks) {
        return analysisRepository.findToShow(id).map(analysis -> {
            AnalyzedPosting posting = AnalyzedPosting.of(analysis);
            // A closed ad is not among the open jobs, and keeps its own level
            Optional<OpenJob> job = openJob(id);
            List<AnalyzedPosting> all = job.map(OpenJob::ads).orElse(List.of());
            List<Seniority> levels = job.map(OpenJob::levels).orElseGet(analysis::getLevels);
            List<AnalyzedPosting> sameJob = SameJob.withoutCopies(all, ad -> ad.id().equals(id));
            List<Place> others = sameJob.size() < 2 ? List.of() : JobGroup.of(cards(sameJob, levels, now)).places().stream()
                    .filter(place -> !place.ad().id().equals(id)).toList();
            return AdPage.of(analysis, posting, levels, card(posting, levels, now), marks.of(id), marks.similarApplication(nameOf(posting)),
                    List.of(), others);
        });
    }

    private Optional<AdPage> ad(JobToShow job, Long id, Instant now, Marks marks) {
        List<Place> places = card(job, now).places();
        return analysisRepository.findToShow(id).map(analysis -> {
            AnalyzedPosting posting = AnalyzedPosting.of(analysis);
            return AdPage.of(analysis, posting, job.levels(), card(posting, job.levels(), now), marks.of(id), marks.similarApplication(nameOf(posting)),
                    places.size() > 1 ? places : List.of(), List.of());
        });
    }

    /**
     * All the jobs of the list, in every page, the newest first. With a city the jobs there come before the remote ones: in a small city
     * they are two or three, and nobody would find them among hundreds. At the end there are the ones that do not say what the filters ask:
     * the list has them only when the visitor wants to see more.
     */
    private List<JobToShow> jobsFor(Instant now, ListAddress list, FilterSettings filters, Marks marks, Map<Long, MarkedJob> lastClick) {
        OpenJobs open = openJobs();
        if (marks != Marks.NONE || !lastClick.isEmpty()) {
            return choose(open.all(), now, list, filters, marks, lastClick);
        }
        // Without marks the list is the same for everybody with these filters
        Asked asked = new Asked(list.days(), list.more(), filters);
        ChosenJobs last = open.chosen().get(asked);
        if (last == null || !now.isBefore(last.until())) {
            last = new ChosenJobs(choose(open.all(), now, list, filters, marks, lastClick), now.plus(keptFor));
            open.chosen().put(asked, last);
        }
        return last.jobs();
    }

    private static List<JobToShow> choose(List<OpenJob> open, Instant now, ListAddress list, FilterSettings filters, Marks marks, Map<Long, MarkedJob> lastClick) {
        return open.stream()
                .map(job -> toShow(job, now, list, filters, marks, lastClick))
                .filter(job -> !job.ads().isEmpty())
                .sorted(Comparator.comparing(JobToShow::isSure).thenComparing(JobToShow::inTheCity).thenComparing(JobToShow::namesTheCity)
                        .thenComparing(job -> job.ads().getFirst().publishedAt()).reversed())
                .toList();
    }

    private Optional<OpenJob> openJob(Long id) {
        return openJobs().all().stream().filter(job -> job.ads().stream().anyMatch(ad -> ad.id().equals(id))).findFirst();
    }

    private static JobToShow toShow(OpenJob job, Instant now, ListAddress list, FilterSettings filters, Marks marks, Map<Long, MarkedJob> lastClick) {
        return toShow(SameJob.withoutCopies(job.ads(), ad -> marks.of(ad.id()) != null).stream()
                .filter(ad -> list.days() == null || !ad.publishedAt().isBefore(now.minus(Duration.ofDays(list.days()))))
                .filter(ad -> marks.of(ad.id()) == null || lastClick.containsKey(ad.id()))
                .toList(), job.levels(), list, filters, lastClick);
    }

    /** Without ads if the filters leave them all out. The places that say too little count only if no other place is good for sure. */
    private static JobToShow toShow(List<AnalyzedPosting> ads, List<Seniority> levels, ListAddress list, FilterSettings filters, Map<Long, MarkedJob> lastClick) {
        List<AnalyzedPosting> sure = new ArrayList<>();
        List<AnalyzedPosting> unsure = new ArrayList<>();
        Set<Question> unanswered = EnumSet.noneOf(Question.class);
        for (AnalyzedPosting ad : ads) {
            Set<Question> questions = filters.unanswered(ad.analysis(), ad.places(), ad.possibleWorkModes(), levels, ad.moving()).orElse(null);
            boolean inTheList = questions != null && (questions.isEmpty() || list.more());
            // The job just marked stays whatever the filters are: after the first login they can be other ones
            if (questions != null && questions.isEmpty() || !inTheList && lastClick.containsKey(ad.id())) {
                sure.add(ad);
            } else if (questions != null) {
                unsure.add(ad);
                unanswered.addAll(questions);
            }
        }
        List<AnalyzedPosting> shown = sure.isEmpty() ? unsure : sure;
        boolean inTheCity = shown.stream().anyMatch(ad -> filters.isInAChosenCity(ad.places(), ad.possibleWorkModes()));
        boolean namesTheCity = shown.stream().anyMatch(ad -> filters.namesAChosenCity(ad.places()));
        return new JobToShow(levels, shown, inTheCity, namesTheCity, sure.isEmpty() ? unanswered : Set.of());
    }

    /** After a mark the job is still open if it has other places, otherwise the next one is. */
    private static Optional<JobToShow> toOpen(List<JobToShow> jobs, Set<Long> justMarked) {
        int marked = justMarked.stream().mapToInt(id -> indexOf(id, jobs)).max().orElse(-1);
        if (marked < 0) {
            return jobs.stream().findFirst();
        }
        return IntStream.iterate(0, i -> i + 1).limit(jobs.size()).mapToObj(i -> jobs.get((marked + i) % jobs.size()))
                .filter(job -> !job.isOnly(justMarked)).findFirst();
    }

    /** -1 if no job has this ad. */
    private static int indexOf(Long id, List<JobToShow> jobs) {
        return id == null ? -1 : IntStream.range(0, jobs.size()).filter(i -> jobs.get(i).ads().stream().anyMatch(ad -> ad.id().equals(id)))
                .findFirst().orElse(-1);
    }

    /**
     * The open jobs, and the last lists that were chosen from them. When the jobs change both go away together: an old list would keep
     * all the old jobs in memory.
     */
    private record OpenJobs(List<OpenJob> all, Map<Asked, ChosenJobs> chosen) {

        OpenJobs(List<OpenJob> all) {
            this(all, Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Asked, ChosenJobs> eldest) {
                    return size() > LISTS_KEPT;
                }
            }));
        }
    }

    /** What decides the jobs of a list for who has no marks. */
    private record Asked(Integer days, boolean more, FilterSettings filters) {
    }

    /** @param until the jobs of the "last 24 hours" change also with the clock */
    private record ChosenJobs(List<JobToShow> jobs, Instant until) {
    }

    /**
     * An open job, before the filters.
     *
     * @param ads    all of them, the newest first
     * @param levels the same for every visitor, so they are chosen once
     */
    private record OpenJob(List<AnalyzedPosting> ads, List<Seniority> levels) {
    }

    /**
     * A job of the list.
     *
     * @param levels count all its ads, also the ones that are not shown, so they do not change after a mark
     * @param ads   the ones to show, the newest first
     * @param inTheCity    one of these ads is for a job in a chosen city, not remote
     * @param namesTheCity one of these ads names a chosen city, also if the job is remote
     * @param unanswered what the filters ask and these ads do not say
     */
    private record JobToShow(List<Seniority> levels, List<AnalyzedPosting> ads, boolean inTheCity, boolean namesTheCity, Set<Question> unanswered) {

        boolean isSure() {
            return unanswered.isEmpty();
        }

        boolean isOnly(Set<Long> marked) {
            return ads.stream().allMatch(ad -> marked.contains(ad.id()));
        }
    }

    /** The same ad that opens with a click on the card. */
    private Long firstAd(JobToShow job, Set<Long> justMarked, Instant now) {
        return card(job, now).places().stream().map(place -> place.ad().id()).filter(id -> !justMarked.contains(id)).findFirst().orElseThrow();
    }

    private JobGroup card(JobToShow job, Instant now) {
        return JobGroup.of(cards(job.ads(), job.levels(), now));
    }

    private List<JobCard> cards(List<AnalyzedPosting> ads, List<Seniority> levels, Instant now) {
        return ads.stream().map(ad -> card(ad, levels, now)).toList();
    }

    private JobCard card(AnalyzedPosting ad, List<Seniority> levels, Instant now) {
        return JobCard.of(ad, levels, freshness(ad, now), now, zone);
    }

    /**
     * All the open jobs, each one with all its ads, the newest first. They are the same for every visitor and change twice a day, so
     * they are read once for everybody and kept for a moment. Then they are read again only if something changed: with thousands of ads it
     * takes longer than the page itself, and with few visitors almost each one of them would wait for it.
     */
    private synchronized OpenJobs openJobs() {
        if (openJobs == null || !Instant.now().isBefore(lookAgainAt)) {
            // Asked before the jobs: a change that arrives in between is read the next time
            String now = analysisRepository.version();
            if (!now.equals(version)) {
                openJobs = new OpenJobs(SameJob.group(analysisRepository.findOpenPostings().stream()
                        .filter(posting -> Verdict.of(posting.analysis(), posting.status()) == Verdict.PASS && !NotOneJob.matches(posting.title()))
                        .sorted(Comparator.comparing(AnalyzedPosting::publishedAt).reversed())
                        .toList()).stream().map(ads -> new OpenJob(ads, SameJob.levels(ads))).toList());
                version = now;
            }
            lookAgainAt = Instant.now().plus(keptFor);
        }
        return openJobs;
    }

    /** Some companies can be late, but not many: otherwise the site does not say it. */
    private boolean updatedToday(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        List<AnalyzedPosting> ads = openJobs().all().stream().flatMap(job -> job.ads().stream()).toList();
        long checkedToday = ads.stream().filter(ad -> LocalDate.ofInstant(ad.lastSeenAt(), zone).equals(today)).count();
        return !ads.isEmpty() && checkedToday * 10 >= ads.size() * 9L;
    }

    static PostingName nameOf(AnalyzedPosting posting) {
        return new PostingName(posting.id(), posting.title(), posting.company(), posting.url(), null, null);
    }

    private Freshness freshness(AnalyzedPosting posting, Instant now) {
        Instant syncedAt = posting.companySyncedAt();
        boolean late = posting.companyFailingSince() != null || syncedAt == null
                || syncedAt.isBefore(syncSchedule.lastSyncTime(now.minus(TIME_TO_SYNC)));
        return Freshness.of(posting.lastSeenAt(), late, now, zone);
    }
}
