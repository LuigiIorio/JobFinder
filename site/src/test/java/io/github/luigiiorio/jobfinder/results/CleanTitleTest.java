package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Real titles, of 28 December 2026. */
class CleanTitleTest {

    @ParameterizedTest
    @CsvSource(delimiter = '>', value = {
            "Data & Backend Software Engineer (f/m/d) > Data & Backend Software Engineer",
            "Junior Backend Engineer (all genders) - Berlin (hybrid) > Junior Backend Engineer - Berlin (hybrid)",
            "Senior Electrical Engineer (m/f/d), Ground Systems > Senior Electrical Engineer, Ground Systems",
            "Senior Software Engineer (f/m/d)- Member profile > Senior Software Engineer - Member profile",
            "Senior Systems Software Engineer (Linux & HPC) - m/f/d > Senior Systems Software Engineer (Linux & HPC)",
            "'Team Lead, Software Development (Python)- all genders ' > Team Lead, Software Development (Python)",
            "Développeur fullstack C# / Angular H/F > Développeur fullstack C# / Angular",
            "Senior Software Engineer m/w/d > Senior Software Engineer",
            "(Senior) Fullstack Engineer (F/M/*) > (Senior) Fullstack Engineer",
            "AI Software Engineer (F/H/NB) > AI Software Engineer",
            "IT Support Engineer (m,f,x) > IT Support Engineer",
            "Senior Flutter Engineer (gn) > Senior Flutter Engineer"})
    void leavesOutTheGenders(String title, String clean) {
        assertThat(CleanTitle.of(title)).isEqualTo(clean);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Frontend Engineer (UI/UX)", "Software Engineer (Backend/Full Stack)", "Embedded Engineer, I/O", "CI/CD Engineer",
            "Senior Backend Engineer (Python/Go)", "Software Engineer - M", "(m/f/d)", " Senior Engineer  - Data"})
    void leavesEverythingElseAsItIs(String title) {
        assertThat(CleanTitle.of(title)).isEqualTo(title);
    }
}
