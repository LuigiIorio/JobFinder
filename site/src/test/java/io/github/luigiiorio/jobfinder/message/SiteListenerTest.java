package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.KafkaInDocker;
import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.company.CompanyMessage;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;

/** The messages of the other two services arrive in the site through a real Kafka. */
@SpringBootTest(properties = {"spring.kafka.admin.auto-create=true", "spring.kafka.listener.auto-startup=true"})
@Import({TestcontainersConfiguration.class, KafkaInDocker.class})
@ExtendWith(OutputCaptureExtension.class)
class SiteListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");
    private static final Duration A_WHILE = Duration.ofSeconds(30);

    @Autowired
    Messages messages;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    AnalysisRepository analyses;

    @Autowired
    JobPostingRepository postings;

    @Test
    void anAdWithItsFactsAndItsCompanyArrives() {
        MadeUpAd ad = MadeUpAd.of(1, "Java Developer", NOW);

        messages.send(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), 2, null, List.of(), null, null, null, List.of(), Map.of()), NOW));
        messages.send(ad.message());
        messages.send(new CompanyMessage(1L, "N26", AtsType.GREENHOUSE, "n26", NOW, NOW, null, null, 80, null));

        await().atMost(A_WHILE).untilAsserted(() -> assertThat(analyses.findOpenPostings()).singleElement().satisfies(shown -> {
            assertThat(shown.title()).isEqualTo("Java Developer");
            assertThat(shown.publishedAt()).isEqualTo(NOW);
            assertThat(shown.analysis().getMinYears()).isEqualTo(2);
            assertThat(shown.companySyncedAt()).isEqualTo(NOW);
        }));
    }

    @Test
    void aMessageThatCannotBeReadIsLeftOutAndTheNextOnesArrive(CapturedOutput output) {
        kafka.send(Topics.POSTINGS, "7", "this is not a posting").join();
        messages.send(MadeUpAd.of(8, "Go Developer", NOW).message());

        await().atMost(A_WHILE).until(() -> postings.existsById(8L));
        assertThat(output).contains("Message left out, topic jobfinder.postings, key 7");
    }
}
