package io.github.luigiiorio.jobfinder.sync;

import java.util.List;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Live view of the Greenhouse postings, read directly from the job boards (not from the database). */
@RestController
public class JobController {

    private final GreenhouseClient greenhouseClient;
    private final CompanyRepository companyRepository;

    public JobController(GreenhouseClient greenhouseClient, CompanyRepository companyRepository) {
        this.greenhouseClient = greenhouseClient;
        this.companyRepository = companyRepository;
    }

    @GetMapping("/jobs")
    public List<Job> jobs() {
        return companyRepository.findByAtsType(AtsType.GREENHOUSE).stream()
                .flatMap(company -> greenhouseClient.fetchPostings(company.getBoardSlug()).stream()
                        .map(posting -> new Job(company.getBoardSlug(), posting.title(), posting.location(),
                                posting.url())))
                .toList();
    }
}
