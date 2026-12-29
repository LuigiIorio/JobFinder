package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.tomcat.autoconfigure.TomcatServerProperties;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SiteApplicationTest {

	@Test
	void contextLoads() {
	}

	/** Tried with 230 people together: with 200 requests at once the memory is full, with 40 it is not. */
	@Test
	void fewRequestsAtOnceSoThatTheMemoryIsEnough(@Autowired TomcatServerProperties tomcat) {
		assertThat(tomcat.getThreads().getMax()).isEqualTo(40);
	}

}
