package io.github.luigiiorio.jobfinder.account;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByEmail(String email);

    /** The identities and the saved jobs go away with the account: the database does it (on delete cascade). */
    @Modifying
    @Query("delete from Account a where a.id = :id")
    void deleteWithEverything(Long id);

    @Modifying
    @Query("delete from Account a where a.lastSeenAt < :limit")
    int deleteNotSeenSince(Instant limit);
}
