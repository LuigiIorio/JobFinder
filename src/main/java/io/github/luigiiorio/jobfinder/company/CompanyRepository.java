package io.github.luigiiorio.jobfinder.company;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    /** The companies whose sync is failing, the one broken for the longest time first. */
    List<Company> findByFailingSinceIsNotNullOrderByFailingSince();

    @Query("""
            select new io.github.luigiiorio.jobfinder.company.Scanned(count(c), sum(c.openings))
            from Company c where c.openings is not null
            """)
    Scanned countScanned();
}
