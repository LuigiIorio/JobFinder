package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ReadingRepository extends JpaRepository<Reading, Long> {

    /** To change it: a message and an answer of Claude can arrive together, and the second one waits for the first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reading r where r.postingId = :postingId")
    Optional<Reading> findToChange(Long postingId);

    /** Open postings that Claude still has to read, newest first. */
    @Query("""
            select new io.github.luigiiorio.jobfinder.posting.WaitingPosting(r.postingId, r.title) from Reading r
            where r.open and r.status = AnalysisStatus.WAITING
            order by r.publishedAt desc, r.postingId desc
            """)
    List<WaitingPosting> findWaiting();

    /** How many open postings have this status. */
    long countByOpenTrueAndStatus(AnalysisStatus status);

    /** The last reading of exactly this text (title, place and description) by this model with these instructions, whatever the posting. */
    Optional<Reading> findFirstByReadHashAndModelAndInstructionsHashOrderByReadAtDesc(String readHash, String model, String instructionsHash);

    /** The open postings to read again, the newest first. The ones with a new text are not here: they are already waiting. */
    @Query("""
            select r.postingId from Reading r
            where r.open and r.status = AnalysisStatus.DONE
              and (r.instructionsHash is null or r.instructionsHash <> :today)
            order by r.publishedAt desc, r.postingId desc
            """)
    List<Long> findReadWithOtherInstructions(String today);

    /** The readings with something new to tell. */
    @Query("select r.postingId from Reading r where r.results > r.resultsSent order by r.readAt, r.postingId")
    List<Long> findToSend();

    /** @param result which one was sent: if another one came out in the meantime, that one is still to send */
    @Transactional
    @Modifying
    @Query("update Reading r set r.resultsSent = :result where r.postingId = :postingId")
    void markSent(Long postingId, int result);

    /** Kafka is new: whatever was sent is to send again. */
    @Transactional
    @Modifying
    @Query("update Reading r set r.resultsSent = 0")
    void markAllToSend();
}
