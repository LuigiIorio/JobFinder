package io.github.luigiiorio.jobfinder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.company.Company;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.login.FakeProviders;
import io.github.luigiiorio.jobfinder.login.LoginProviders;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.PostingContent;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Starts the site to try the login by hand, with a database of its own and made-up ads: infra/try-login.ps1.
 * Without keys a fake Google and a fake GitHub ask who I am. It lives with the tests, so it never goes online.
 */
public class TryTheSite {

    public static void main(String[] args) {
        SpringApplication.from(JobfinderApplication::main).with(Trial.class).run(args);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Trial {

        @Bean
        @Primary
        LoginProviders trialLoginProviders(LoginProviders loginProviders) {
            return loginProviders.isLoginPossible() ? loginProviders : new FakeProviders(9081).registrations();
        }

        /** Only the first time: the marks refer to these ads, so they must stay the same. */
        @Bean
        ApplicationRunner madeUpAds(CompanyRepository companies, JobPostingRepository postings, AnalysisRepository analyses) {
            return arguments -> {
                List<Company> all = companies.findAll();
                all.forEach(company -> company.syncSucceeded(Instant.now(), 80)); // made up too: the trial downloads nothing
                companies.saveAll(all);
                String[][] places = {{"DE", "Berlin"}, {"ES", "Madrid"}, {"NL", "Amsterdam"}, {"IT", "Milan"}, {"IE", "Dublin"}};
                if (postings.count() == 24) {
                    // Added later: a job with one ad in each place
                    for (int i = 0; i < places.length; i++) {
                        save(postings, analyses, all.get(6), "Senior Software Engineer, Search", places[i], 24 + i);
                    }
                }
                if (postings.count() > 0) {
                    return;
                }
                List<Company> some = companies.findAll().stream().limit(6).toList();
                String[] titles = {"Backend Developer (Java)", "Senior Platform Engineer", "Junior Software Engineer", "Full Stack Developer",
                        "Kotlin Developer", "Software Engineer, Payments"};
                for (int i = 0; i < 24; i++) {
                    // The same title in the same company more than once: the same job in several countries
                    save(postings, analyses, some.get(i % 6), titles[i / 2 % 6], places[i % 5], i);
                }
            };
        }

        private static void save(JobPostingRepository postings, AnalysisRepository analyses, Company company, String title, String[] place, int i) {
            Instant published = Instant.now().minus(Duration.ofHours(10L * i + 1));
            JobPosting posting = new JobPosting(company, "trial-" + i, new PostingContent(title, place[1],
                    "<h3>About the job</h3><p>A made-up ad, only to try the site.</p>", "https://example.com/" + i, published, null), published);
            posting.analysisDone();
            postings.save(posting);
            Analysis analysis = new Analysis(posting);
            analysis.update(new Facts(true, List.of(place[0]), List.of(place[1]), i % 3 == 0 ? null : i % 6, Seniority.values()[i % 3],
                    List.of("English"), null, i % 2 == 0 ? WorkMode.HYBRID : null, i % 4 == 0 ? ContractType.PERMANENT : null,
                    List.of("Java", "Spring", "PostgreSQL"), Map.of(Fact.LANGUAGES, new Origin(Origin.Source.INFERRED, "The ad is in English."))),
                    "made-up", published);
            analyses.save(analysis);
        }
    }
}
