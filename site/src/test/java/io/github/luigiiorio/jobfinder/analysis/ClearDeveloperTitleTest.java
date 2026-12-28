package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClearDeveloperTitleTest {

    @ParameterizedTest
    @ValueSource(strings = {"Senior Software Engineer (Go), Security Platform", "Backend Engineer, Datalake",
            "Front-End Engineer (React)", "Growth Engineer (Full Stack Engineer)", "Python Developer - AI",
            "Software Engineering Consultant (2026/27 Graduate)", "Software Engineer, International Payments"})
    void clearDeveloperTitles(String title) {
        assertThat(ClearDeveloperTitle.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Security Engineer", "Solutions Architect", "Software Engineering Manager",
            "Senior Director, Software Engineering", "Product Owner Monitoring Software",
            "Graduate ASIC Front-End Design Engineer", "Staff Software Engineer in Test", "Software Engineer Intern",
            "Mechanical Engineer"})
    void everythingElse(String title) {
        assertThat(ClearDeveloperTitle.matches(title)).isFalse();
    }
}
