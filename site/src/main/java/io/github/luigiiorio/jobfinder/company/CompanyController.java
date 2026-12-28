package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;
import java.util.List;

import io.github.luigiiorio.jobfinder.apidocs.ApiDocs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Sync")
public class CompanyController {

    private final CompanyRepository companyRepository;

    public CompanyController(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @GetMapping("/companies/failing")
    @Operation(summary = "List the companies whose sync is failing", description = """
            The companies whose last sync failed, the one broken for the longest time first. Empty if all is well.
            After 7 days without its job board a company is switched off: it stays in this list, with the date.""")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    public List<FailingCompany> failing() {
        Instant now = Instant.now();
        return companyRepository.findByFailingSinceIsNotNullOrderByFailingSince().stream()
                .map(company -> FailingCompany.from(company, now))
                .toList();
    }
}
