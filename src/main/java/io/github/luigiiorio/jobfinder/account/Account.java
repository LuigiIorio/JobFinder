package io.github.luigiiorio.jobfinder.account;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A user of the site. Deleting its row deletes everything about it: the other tables follow on their own. */
@Entity
@Table(name = "account")
class Account {

    /** The day of the last visit is enough: without this, every page would write in the database. */
    private static final Duration SEEN_AGAIN_AFTER = Duration.ofDays(1);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;
    private String name;
    private String filters; // null until they are chosen
    private Instant createdAt;
    private Instant lastSeenAt;

    protected Account() {
        // for JPA
    }

    Account(String email, String name, Instant now) {
        this.email = email;
        this.name = name;
        this.createdAt = now;
        this.lastSeenAt = now;
    }

    void seen(Instant now) {
        if (lastSeenAt.isBefore(now.minus(SEEN_AGAIN_AFTER))) {
            lastSeenAt = now;
        }
    }

    void changeEmail(String newEmail) {
        email = newEmail;
    }

    void changeName(String newName) {
        name = newName;
    }

    void changeFilters(String json) {
        filters = json;
    }

    Long getId() {
        return id;
    }

    String getEmail() {
        return email;
    }

    String getName() {
        return name;
    }

    String getFilters() {
        return filters;
    }

    Instant getLastSeenAt() {
        return lastSeenAt;
    }
}
