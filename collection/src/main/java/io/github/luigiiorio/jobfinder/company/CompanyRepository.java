package io.github.luigiiorio.jobfinder.company;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    List<Company> findByAtsTypeAndSwitchedOffAtIsNull(AtsType type);

    /** The companies with something new to tell. */
    @Query("select c.id from Company c where c.changes > c.changesSent order by c.id")
    List<Long> findToSend();

    @Transactional
    @Modifying
    @Query("update Company c set c.changesSent = :change where c.id = :id")
    void markSent(Long id, int change);

    /** Kafka is new: whatever was sent is to send again. */
    @Transactional
    @Modifying
    @Query("update Company c set c.changesSent = 0")
    void markAllToSend();
}
