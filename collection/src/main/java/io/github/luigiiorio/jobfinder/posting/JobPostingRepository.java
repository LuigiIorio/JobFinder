package io.github.luigiiorio.jobfinder.posting;

import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /** All postings of a company, closed ones included, so a posting that comes back can be reopened. */
    List<JobPosting> findByCompany(Company company);

    @Query("select p.title from JobPosting p where p.company = :company and p.closedAt is null")
    Set<String> findOpenTitles(Company company);

    @Query("select p from JobPosting p where p.company.atsType in :jobBoards and p.closedAt is null")
    List<JobPosting> findOpenOn(Set<AtsType> jobBoards);

    /** The postings that are not as they were sent. */
    @Query("select p.id from JobPosting p where p.changes > p.changesSent order by p.id")
    List<Long> findToSend();

    @Query("select p from JobPosting p join fetch p.company where p.id = :id")
    JobPosting findWithCompany(Long id);

    /** @param change which one was sent: if another one came in the meantime, that one is still to send */
    @Transactional
    @Modifying
    @Query("update JobPosting p set p.changesSent = :change where p.id = :id")
    void markSent(Long id, int change);

    /** Kafka is new: whatever was sent is to send again. */
    @Transactional
    @Modifying
    @Query("update JobPosting p set p.changesSent = 0")
    void markAllToSend();
}
