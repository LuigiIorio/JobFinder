package io.github.luigiiorio.jobfinder;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import io.github.luigiiorio.jobfinder.analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/** Thousands of made-up jobs that look like the real ones, to see how the site holds. The same ones at every run. */
class ManyMadeUpAds {

    private static final List<String> COMPANIES = List.of("Nordlicht", "Kestrel Labs", "Papaya Bank", "Oakbridge", "Lumen Grid", "Tern Mobility",
            "Mosaic Health", "Vela Robotics", "Quarry Data", "Fjord Pay", "Saffron Travel", "Harbor Cloud", "Juniper Games", "Tidal Energy",
            "Copper Mail", "Alpenweg", "Bluebird Learning", "Cobalt Security", "Delta Kitchen", "Ember Studio", "Foxglove", "Granite Search",
            "Heron Maps", "Indigo Retail", "Kiln Works", "Larch Legal", "Meridian Air", "Nimbus Post", "Opal Insurance", "Pine and Co");
    private static final List<String> TITLES = List.of("Backend Developer (Java)", "Software Engineer, Payments", "Frontend Engineer", "Full Stack Developer",
            "Platform Engineer", "Kotlin Developer", "Site Reliability Engineer", "Data Engineer", "iOS Engineer", "Android Developer",
            "Software Engineer (f/m/d)", "Machine Learning Engineer", "Go Developer", "Software Engineer 3, Search and Developer Experience",
            "Python Developer", "Cloud Infrastructure Engineer", "Embedded Software Engineer", "Software Engineer, Identity",
            "React Developer", "Security Engineer", "DevOps Engineer", "Web Developer", "Software Engineer, Data & Analytics Platform (all genders)",
            "Rust Engineer", "API Engineer");
    private static final List<List<String>> STACKS = List.of(
            List.of("Java", "Spring Boot", "PostgreSQL", "Kafka", "Docker", "AWS", "Kubernetes", "Terraform"),
            List.of("TypeScript", "React", "Node.js", "GraphQL", "Jest", "Playwright", "CSS"),
            List.of("Python", "Django", "PostgreSQL", "Redis", "Celery", "GCP"),
            List.of("Go", "gRPC", "Kubernetes", "Prometheus", "AWS"),
            List.of("Kotlin", "Android", "Jetpack Compose", "Gradle"),
            List.of("Rust", "C++", "Linux", "CMake", "Yocto", "Python", "Git", "Jenkins", "Docker", "ROS"));
    private static final List<List<String>> PLACES = List.of(List.of("DE", "Berlin"), List.of("ES", "Madrid"), List.of("NL", "Amsterdam"),
            List.of("IT", "Milan"), List.of("IE", "Dublin"), List.of("FR", "Paris"), List.of("DE", "Munich"), List.of("PL", "Warsaw"),
            List.of("SE", "Stockholm"), List.of("PT", "Lisbon"));
    private static final String TEXT = "<h3>About the job</h3><p>A made-up ad, only to try the site. "
            + "You will join a team of eight people who build and run the services our customers use every day.</p>"
            + "<h3>What you will do</h3><ul><li>Design, write and run new features, from the first idea to production.</li>"
            + "<li>Review the code of your team and help the others to grow.</li><li>Keep our services fast, safe and simple.</li></ul>"
            + "<h3>What we are looking for</h3><ul><li>Experience with the technologies above, or with similar ones.</li>"
            + "<li>You explain your choices clearly, in writing too.</li><li>You care about tests.</li></ul>"
            + "<h3>What we offer</h3><ul><li>30 days of holidays.</li><li>A budget to learn.</li><li>A computer of your choice.</li></ul>";

    private final Random random = new Random(7);
    private final SiteCopy site;
    private long lastId;

    ManyMadeUpAds(SiteCopy site) {
        this.site = site;
    }

    /** @param jobs how many cards the list will have. One in ten is in many places, so the ads are more */
    void save(int jobs) {
        for (int i = 0; i < COMPANIES.size(); i++) {
            site.receive(new CompanyMessage((long) i + 1, COMPANIES.get(i), AtsType.GREENHOUSE, "company-" + i, Instant.EPOCH, Instant.now(), null, null, 420, null));
        }
        Set<String> used = new HashSet<>();
        for (int job = 0; job < jobs; job++) {
            int company = random.nextInt(COMPANIES.size());
            String title = any(TITLES);
            // The same title in the same company would be the same job
            for (int i = 2; !used.add(company + title); i++) {
                title = title.replaceFirst(" - Team \\d+$", "") + " - Team " + i;
            }
            save(company, title, Instant.now().minus(Duration.ofMinutes(35L * job + 5)), random.nextInt(10) == 0 ? 2 + random.nextInt(7) : 1);
        }
    }

    private void save(int company, String title, Instant published, int howManyPlaces) {
        Integer years = random.nextInt(2) == 0 ? null : 1 + random.nextInt(8);
        Seniority level = years == null ? Seniority.values()[random.nextInt(3)] : years < 3 ? Seniority.JUNIOR : years < 6 ? Seniority.MID : Seniority.SENIOR;
        List<String> stack = any(STACKS);
        ContractType contract = random.nextInt(4) == 0 ? ContractType.PERMANENT : null;
        Boolean residence = random.nextInt(5) == 0 ? random.nextInt(3) > 0 : null;
        List<List<String>> places = new ArrayList<>(PLACES);
        Collections.shuffle(places, random);
        for (List<String> place : places.subList(0, howManyPlaces)) {
            WorkMode workMode = random.nextInt(3) == 0 ? null : WorkMode.values()[random.nextInt(WorkMode.values().length)];
            List<String> languages = random.nextInt(6) == 0 && place.getFirst().equals("DE") ? List.of("English", "German") : List.of("English");
            MadeUpAd ad = MadeUpAd.of(++lastId, title, published).of(company + 1, COMPANIES.get(company)).withText(TEXT).arrivesIn(site);
            site.receive(ad.read(new Facts(true, List.of(place.get(0)), List.of(place.get(1)), years, level, languages, residence, workMode, contract, stack,
                    origins(place.get(1), years, residence, languages, workMode, contract)), published));
        }
    }

    private static Map<Fact, Origin> origins(String city, Integer years, Boolean residence, List<String> languages, WorkMode workMode,
                                             ContractType contract) {
        Map<Fact, Origin> origins = new EnumMap<>(Fact.class);
        origins.put(Fact.PLACE, new Origin(Origin.Source.STATED, "Location: " + city));
        origins.put(Fact.SENIORITY, new Origin(Origin.Source.INFERRED, "Works on features from the first idea to production, and reviews the code of the team."));
        origins.put(Fact.LANGUAGES, languages.size() > 1 ? new Origin(Origin.Source.STATED, "Fluent in English and German")
                : new Origin(Origin.Source.INFERRED, "The ad is in English."));
        if (years != null) {
            origins.put(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, years + "+ years of experience as a software developer"));
        }
        if (residence != null) {
            origins.put(Fact.RESIDENCE, new Origin(Origin.Source.STATED, residence ? "You already live in the country" : "We help you to move here"));
        }
        if (workMode != null) {
            origins.put(Fact.WORK_MODE, new Origin(Origin.Source.STATED, switch (workMode) {
                case REMOTE -> "Work from anywhere in the country";
                case HYBRID -> "Two days a week in the office, the others where you like";
                case ONSITE -> "You work with the team in our office";
            }));
        }
        if (contract != null) {
            origins.put(Fact.CONTRACT_TYPE, new Origin(Origin.Source.STATED, "A permanent contract from the first day"));
        }
        return origins;
    }

    private <T> T any(List<T> some) {
        return some.get(random.nextInt(some.size()));
    }
}
