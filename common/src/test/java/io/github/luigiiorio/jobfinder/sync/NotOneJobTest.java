package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The titles are real ones, of December 2026. */
class NotOneJobTest {

    @ParameterizedTest
    @ValueSource(strings = {"Join our Senior Software Engineer Talent Network", "Join our Software Engineer Intern & Assistant Network",
            "Join our Talent Pool - Software Engineering (F/M/D)", "Wellhub Talent Pool | Software Engineer ", "(Talent Pool) CRM Developer - Latin America",
            "Talent Pool: Senior AI-native Fullstack Engineer (m/f/d)", "Engine Programmer – Open Application | Programmeur moteur - candidature libre",
            "Speculative Application - Member of Technical Staff", "Product Engineering - Future Opportunities",
            "Apply Here: Future Product & Engineering Leadership Roles!"})
    void aCollectionOfCvsIsNotAJob(String title) {
        assertThat(NotOneJob.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Software Engineer - Talent Tooling", "Software Engineer Supernetwork", "Community Engineer (multiple roles and seniority levels)",
            "Site Reliability Engineer (SRE) - Early Talent", "Software Engineer, Network", "Senior GenAI Engineer - AI Backbone Community",
            "Software Engineer, Talent Network", "Intermediate Backend Engineer, Pipeline Authoring", "Software Engineer, Open Application Platform",
            "Backend Engineer, Futures"})
    void aJobStaysAJob(String title) {
        assertThat(NotOneJob.matches(title)).isFalse();
    }
}
