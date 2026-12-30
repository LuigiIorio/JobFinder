package io.github.luigiiorio.jobfinder.online;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * .github/check-site.sh on the real pages. If a page changes and the script does not find its things any more, this test fails here:
 * otherwise a good version would go online and be taken back.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@EnabledOnOs(OS.LINUX)
class CheckSiteTest {

    @LocalServerPort
    int port;

    @Autowired
    SiteCopy siteCopy;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void theRealPagesPassTheCheck() throws Exception {
        Instant now = Instant.now();
        MadeUpAd ad = MadeUpAd.of(1, "Developer", now).arrivesIn(siteCopy);
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), null, Seniority.JUNIOR, List.of("English"), null, WorkMode.HYBRID,
                null, List.of(), Map.of()), now));

        assertThat(check()).isEmpty();
    }

    @Test
    void aSiteWithoutJobsDoesNotPass() throws Exception {
        assertThat(check()).contains("/ has no /postings/");
    }

    private String check() throws Exception {
        Path script = Path.of("").toAbsolutePath().getParent().resolve(".github/check-site.sh");
        ProcessBuilder builder = new ProcessBuilder("bash", script.toString(), "http://localhost:" + port).redirectErrorStream(true);
        builder.environment().putAll(Map.of("PAUSE", "0", "NO_PROXY", "localhost"));
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor()).as(output).isEqualTo(output.isEmpty() ? 0 : 1);
        return output;
    }
}
