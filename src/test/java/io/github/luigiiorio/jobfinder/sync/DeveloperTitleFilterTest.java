package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DeveloperTitleFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Senior Staff Backend Engineer", "Software Engineer III", "Android Engineer", "Full-Stack Developer",
            "Member of Technical Staff", "Senior SRE", "iOS Tech Lead", "Python Developer",
            "Backend Engineer, Sales Tools",
            "Engineering Manager" // in doubt: the analysis decides
    })
    void letsDeveloperTitlesIn(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Senior Product Marketing Manager", "AFC Analyst ", "Enterprise Account Executive DACH (f/m/d)",
            "Business Development Manager", "Senior Legal Counsel Banking Law",
            "DACH Senior Solution Engineer (f/m/d)", "Solutions Engineer", "Sales Engineer", "Pre-Sales Engineer",
            "Business Developer - French Speaking", "Key Business Developer, Jewellery"
    })
    void keepsOtherTitlesOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }
}
