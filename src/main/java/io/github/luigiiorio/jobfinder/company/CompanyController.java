package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CompanyController {

    private final CompanyRepository companyRepository;

    public CompanyController(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    /** The companies whose last sync failed, the one broken for the longest time first. Empty if all is well. */
    @GetMapping("/companies/failing")
    public List<FailingCompany> failing() {
        Instant now = Instant.now();
        return companyRepository.findByFailingSinceIsNotNullOrderByFailingSince().stream()
                .map(company -> FailingCompany.from(company, now))
                .toList();
    }
}
