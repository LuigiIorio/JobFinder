package io.github.luigiiorio.jobfinder.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import io.github.luigiiorio.jobfinder.security.MovingClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Anybody can write here. BrowserTest has the errors of a real browser. */
@ExtendWith(OutputCaptureExtension.class)
class ScriptErrorControllerTest {

    private final MovingClock clock = new MovingClock();
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ScriptErrorController(clock)).build();

    @Test
    void nobodyWritesAFalseLineOrTooMuch(CapturedOutput output) throws Exception {
        send(error("x\n2026-12-30T10:00:00Z ERROR false " + "a".repeat(500), "/jobs.js", 1));
        assertThat(written(output)).isEqualTo(1);
        assertThat(output.toString().lines()).noneMatch(line -> line.startsWith("2026-12-30T10:00:00Z")).allMatch(line -> line.length() < 450);
    }

    /** Also the day after, and from other visitors and pages: a mistake that I already know is not another email. */
    @Test
    void theSameErrorIsWrittenOnce(CapturedOutput output) throws Exception {
        for (int visitor = 0; visitor < 100; visitor++) {
            send(error("x", "/jobs.js", 1));
        }
        clock.goOn(Duration.ofDays(1));
        send(error("x", "/jobs.js", 1));
        assertThat(written(output)).isEqualTo(1);
    }

    @Test
    void theNewErrorsOfADayAreFew(CapturedOutput output) throws Exception {
        for (int line = 1; line < 100; line++) {
            send(error("x", "/jobs.js", line));
        }
        assertThat(written(output)).isEqualTo(ScriptErrorController.MOST_IN_A_DAY);

        clock.goOn(Duration.ofDays(1));
        send(error("x", "/jobs.js", 200));
        assertThat(written(output)).isEqualTo(ScriptErrorController.MOST_IN_A_DAY + 1);
    }

    @Test
    void whatIsNotFromOurPagesIsLeftOut(CapturedOutput output) throws Exception {
        send(error("x", "https://example.com/a.js", 1));
        send(error("x", "/jobs.js", 1).header("Sec-Fetch-Site", "cross-site"));
        send(post("/script-error").param("what", "x").param("file", "/jobs.js").param("line", "1").param("page", "/").header("User-Agent", "curl/8.17.0"));
        assertThat(written(output)).isZero();
    }

    private void send(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request).andExpect(status().isNoContent());
    }

    private static long written(CapturedOutput output) {
        return output.toString().lines().filter(line -> line.contains("A script broke")).count();
    }

    private static MockHttpServletRequestBuilder error(String what, String file, int line) {
        return post("/script-error").header("User-Agent", "Mozilla/5.0").param("what", what).param("file", file).param("line", "" + line).param("page", "/");
    }
}
