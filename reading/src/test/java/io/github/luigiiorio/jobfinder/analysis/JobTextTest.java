package io.github.luigiiorio.jobfinder.analysis;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JobTextTest {

    /** Claude is paid by the length: an endless ad must not cost more than a long one. */
    @Test
    void anEndlessAdIsCut() {
        JobText text = JobText.of("Developer", "Berlin", "<p>Java first.</p>" + "<p>word</p>".repeat(100_000));
        assertThat(text.description()).hasSize(JobText.LONGEST).startsWith("Java first.\nword");
        assertThat(JobText.of("Developer", "Berlin", "<p>Java</p>").description()).isEqualTo("Java");
    }
}
