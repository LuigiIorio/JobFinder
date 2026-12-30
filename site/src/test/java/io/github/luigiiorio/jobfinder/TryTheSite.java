package io.github.luigiiorio.jobfinder;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.login.FakeProviders;
import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.login.LoginProviders;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Starts the site to try the login by hand, with a database of its own and made-up ads: infra/try-login.ps1.
 * With trial.jobs=2000 there are that many jobs, to see how the site holds.
 * Without keys a fake Google and a fake GitHub ask who I am. It lives with the tests, so it never goes online.
 */
public class TryTheSite {

    public static void main(String[] args) {
        SpringApplication.from(SiteApplication::main).with(Trial.class).run(args);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Trial {

        @Bean
        @Primary
        LoginProviders trialLoginProviders(LoginProviders loginProviders, @Value("${trial.login-port:9081}") int port) {
            return loginProviders.isLoginPossible() ? loginProviders : new FakeProviders(port).registrations();
        }

        /** Only the first time: the marks refer to these ads, so they must stay the same. */
        @Bean
        ApplicationRunner madeUpAds(JobPostingRepository postings, SiteCopy site, @Value("${trial.jobs:0}") int jobs) {
            return arguments -> {
                if (jobs > 0) {
                    if (postings.count() == 0) {
                        new ManyMadeUpAds(site).save(jobs);
                    }
                    return;
                }
                String[] companies = {"N26", "Monzo", "Contentful", "Pigment", "FINN", "Malt", "Adyen"};
                String[] titles = {"Backend Developer (Java)", "Senior Platform Engineer", "Junior Software Engineer", "Full Stack Developer",
                        "Kotlin Developer", "Software Engineer, Payments"};
                String[][] places = {{"DE", "Berlin"}, {"ES", "Madrid"}, {"NL", "Amsterdam"}, {"IT", "Milan"}, {"IE", "Dublin"}};
                for (int i = 0; i < companies.length; i++) {
                    site.receive(new CompanyMessage((long) i + 1, companies[i], AtsType.GREENHOUSE, companies[i].toLowerCase(Locale.ROOT),
                            Instant.EPOCH, Instant.now(), null, null, 1900, null));
                }
                if (postings.count() == 0) {
                    for (int i = 0; i < 24; i++) {
                        // The same title in the same company more than once: the same job in several countries
                        save(site, i, i % 6 + 1, companies[i % 6], titles[i / 2 % 6], places[i % 5]);
                    }
                }
                if (postings.count() == 24) {
                    // Added later: a job with one ad in each place
                    for (int i = 0; i < places.length; i++) {
                        save(site, 24 + i, 7, companies[6], "Senior Software Engineer, Search", places[i]);
                    }
                }
                if (postings.count() == 29) {
                    // Added later too: cities to look for in the search, two of them with the same name
                    String[][] others = {{"DE", "Augsburg"}, {"DE", "Metzingen"}, {"DE", "Halle, Saxony-Anhalt"}, {"DE", "Halle, North Rhine-Westphalia"},
                            {"DE", "Frankfurt am Main"}, {"PL", "Łódź"}, {"IT", "Bergamo"}, {"IT", "L'Aquila"}};
                    for (int i = 0; i < others.length; i++) {
                        save(site, 29 + i, 5, companies[4], "Software Engineer, " + others[i][1], others[i]);
                    }
                }
            };
        }

        private static void save(SiteCopy site, int i, long companyId, String company, String title, String[] place) {
            Instant published = Instant.now().minus(Duration.ofHours(10L * i + 1));
            MadeUpAd ad = MadeUpAd.of(i + 1, title, published).of(companyId, company)
                    .withText("<h3>About the job</h3><p>A made-up ad, only to try the site.</p>").arrivesIn(site);
            boolean contradiction = i % 12 == 1; // in all the places of the job
            Map<Fact, List<Side>> unclear = !contradiction ? Map.of() : Map.of(Fact.WORK_MODE, List.of(new Side(List.of("HYBRID"), "Hybrid", true),
                    new Side(List.of("REMOTE"), "This is a fully remote role, open to everyone in the EU", false)));
            Boolean onlyResidents = i % 12 == 0 ? Boolean.FALSE : i % 12 == 2 ? Boolean.TRUE : null; // in all the places of the job too
            Map<Fact, Origin> origins = new EnumMap<>(Map.of(Fact.LANGUAGES, new Origin(Origin.Source.INFERRED, "The ad is in English.")));
            if (onlyResidents != null) {
                origins.put(Fact.RESIDENCE, new Origin(Origin.Source.STATED, onlyResidents ? "You must be currently based in the country of the office."
                        : "We offer full visa and relocation support for international candidates."));
            }
            site.receive(ad.read(new Facts(true, List.of(place[0]), List.of(place[1]), i % 3 == 0 ? null : i % 6, Seniority.values()[i % 3],
                    List.of("English"), onlyResidents, i % 2 == 0 && !contradiction ? WorkMode.HYBRID : null, i % 4 == 0 ? ContractType.PERMANENT : null,
                    List.of("Java", "Spring", "PostgreSQL"), origins)
                    .withDoubts(contradiction ? Seniority.SENIOR : null, unclear),
                    published));
        }
    }
}
