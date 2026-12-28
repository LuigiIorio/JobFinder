package io.github.luigiiorio.jobfinder.company;

import java.util.List;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    /** The companies whose sync is failing, the one broken for the longest time first. */
    List<Company> findByFailingSinceIsNotNullOrderByFailingSince();

    /** A message about the company and one about its first ad can arrive at the same moment: only one of them adds it. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO company (id, name) VALUES (:id, :name) ON CONFLICT (id) DO NOTHING")
    void addIfMissing(Long id, String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :id")
    Company findToChange(Long id);

    @Query("""
            select new io.github.luigiiorio.jobfinder.company.Scanned(count(distinct c.name), sum(c.openings))
            from Company c where c.openings is not null and c.switchedOffAt is null
            """)
    Scanned countScanned();
}
