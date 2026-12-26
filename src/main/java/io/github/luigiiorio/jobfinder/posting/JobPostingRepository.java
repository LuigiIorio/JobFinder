package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import io.github.luigiiorio.jobfinder.company.Company;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /** All postings of a company, closed ones included, so a posting that comes back can be reopened. */
    List<JobPosting> findByCompany(Company company);
}
