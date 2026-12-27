package io.github.luigiiorio.jobfinder.analysis;

import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** How many answers of Claude were paid on one day, good or unusable. */
@Entity
public class AnalysisDay {

    @Id
    private LocalDate day;
    private int paidAnswers;

    protected AnalysisDay() {
        // for JPA
    }

    public AnalysisDay(LocalDate day) {
        this.day = day;
    }

    public void addPaidAnswer() {
        paidAnswers++;
    }

    public int getPaidAnswers() {
        return paidAnswers;
    }
}
