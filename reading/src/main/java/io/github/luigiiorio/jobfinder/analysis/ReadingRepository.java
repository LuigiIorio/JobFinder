package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.posting.WaitingPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.DeveloperTitleFilter;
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

    /**
     * Open postings that Claude still has to read, newest first. The ones that the title filter does not let in any more are left
     * out: they arrived when it was wider. If one was already read it stays on the site, and its new text is read too.
     */
    default List<WaitingPosting> findWaiting() {
        return findNotReadYet().stream()
                .filter(posting -> posting.readBefore() || DeveloperTitleFilter.matches(posting.title())).toList();
    }

    @Query("""
            select new io.github.luigiiorio.jobfinder.posting.WaitingPosting(r.postingId, r.title, r.readAt is not null) from Reading r
            where r.open and r.status = AnalysisStatus.WAITING
            order by r.publishedAt desc, r.postingId desc
            """)
    List<WaitingPosting> findNotReadYet();

    /** The last reading of exactly this text (title, place, work mode of the job page and description) by this model with these instructions, whatever the posting. */
    @Query("""
            select r from Reading r
            where r.readHash = :readHash and r.model = :model and r.instructionsHash = :instructionsHash
              and r.boardWorkMode is not distinct from :boardWorkMode
            order by r.readAt desc
            limit 1
            """)
    Optional<Reading> findSameRead(String readHash, String model, String instructionsHash, WorkMode boardWorkMode);

    /** The open postings to read again, the newest first. The ones with a new text are not here: they are already waiting. */
    default List<Long> findReadWithOtherInstructions(String today) {
        return findOldReadings(today).stream().map(OldReading::postingId).toList();
    }

    @Query("""
            select new io.github.luigiiorio.jobfinder.analysis.ReadingRepository$OldReading(r.postingId, r.title, r.facts, r.boardWorkMode) from Reading r
            where r.open and r.status = AnalysisStatus.DONE
              and (r.instructionsHash is null or r.instructionsHash <> :today)
            order by r.publishedAt desc, r.postingId desc
            """)
    List<OldReading> findOldReadings(String today);

    /** @param boardWorkMode null if the job board does not say it */
    record OldReading(Long postingId, String title, Facts facts, WorkMode boardWorkMode) {
    }

    /** The open postings that the app stopped trying to read, the newest first. */
    @Query("select r from Reading r where r.open and r.status = AnalysisStatus.FAILED order by r.publishedAt desc, r.postingId desc")
    List<Reading> findOpenAndFailed();

    /** The open postings with the facts of a reading. */
    @Query("select r.postingId from Reading r where r.open and r.facts is not null order by r.postingId")
    List<Long> findOpenAndRead();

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
