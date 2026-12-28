package io.github.luigiiorio.jobfinder.company;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    /** The companies whose sync is failing, the one broken for the longest time first. */
    List<Company> findByFailingSinceIsNotNullOrderByFailingSince();
}
