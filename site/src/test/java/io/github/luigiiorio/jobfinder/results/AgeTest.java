package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AgeTest {

    @ParameterizedTest
    @CsvSource({"-1, Today", "0, Today", "1, Yesterday", "3, 3 days ago", "6, 6 days ago", "7, 1 week ago", "14, 2 weeks ago", "59, 8 weeks ago",
            "60, 2 months ago", "364, 12 months ago", "365, 1 year ago", "800, 2 years ago"})
    void theAgeIsInWords(long days, String words) {
        assertThat(Age.inWords(days)).isEqualTo(words);
    }
}
