package io.github.luigiiorio.jobfinder.problem;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Something wrong on the site, in the words of a visitor. */
@Entity
class ProblemReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String message;
    private String email;
    private String page;
    private Instant reportedAt;

    protected ProblemReport() {
    }

    /**
     * @param email null if no answer is wanted
     * @param page  null if it is not known
     */
    ProblemReport(String message, String email, String page, Instant reportedAt) {
        this.message = message;
        this.email = email;
        this.page = page;
        this.reportedAt = reportedAt;
    }

    String getMessage() {
        return message;
    }

    String getEmail() {
        return email;
    }

    String getPage() {
        return page;
    }

    Instant getReportedAt() {
        return reportedAt;
    }
}
