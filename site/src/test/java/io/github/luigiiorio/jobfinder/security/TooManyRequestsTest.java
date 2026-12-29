package io.github.luigiiorio.jobfinder.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TooManyRequestsTest {

    private static final int AT_ONCE = 100;

    private final MovingClock clock = new MovingClock();
    private final TooManyRequests filter = new TooManyRequests(AT_ONCE, 10, clock);
    private int reachedTheSite;

    @Test
    void overTheLimitTheSiteDoesNotEvenSeeTheRequest() throws Exception {
        for (int i = 0; i < 10_000; i++) {
            ask("1.1.1.1", "/");
        }
        assertThat(reachedTheSite).isEqualTo(AT_ONCE);

        MockHttpServletResponse refused = ask("1.1.1.1", "/");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("10");
        assertThat(refused.getContentAsString()).contains("try again");
        assertThat(ask("2.2.2.2", "/").getStatus()).isEqualTo(200); // the other visitors do not notice
    }

    @Test
    void whoSlowsDownIsServedAgain() throws Exception {
        for (int i = 0; i < 2 * AT_ONCE; i++) {
            ask("1.1.1.1", "/");
        }
        clock.goOn(Duration.ofSeconds(1));
        reachedTheSite = 0;
        for (int i = 0; i < AT_ONCE; i++) {
            ask("1.1.1.1", "/");
        }
        assertThat(reachedTheSite).isEqualTo(10);
    }

    @Test
    void whoStaysUnderTheSpeedIsNeverStopped() throws Exception {
        for (int i = 0; i < 100 * AT_ONCE; i++) {
            assertThat(ask("1.1.1.1", "/").getStatus()).isEqualTo(200);
            clock.goOn(Duration.ofMillis(100));
        }
    }

    @Test
    void aLongAnswerCountsMore() throws Exception {
        for (String page : new String[] {"/preview.png", "/%70review.png", "/swagger-ui/swagger-ui-bundle.js", "/preview.png", "/preview.png"}) {
            assertThat(ask("1.1.1.1", page).getStatus()).isEqualTo(200);
        }
        assertThat(AT_ONCE / TooManyRequests.LONG).isEqualTo(5);
        assertThat(ask("1.1.1.1", "/").getStatus()).isEqualTo(429);
    }

    @Test
    void theChecksOfAwsAlwaysPass() throws Exception {
        for (int i = 0; i < 2 * AT_ONCE; i++) {
            assertThat(ask("10.0.0.7", "/actuator/health/readiness").getStatus()).isEqualTo(200);
            ask("1.1.1.1", "/actuator/health/readiness");
        }
        assertThat(ask("1.1.1.1", "/actuator/health/readiness").getStatus()).isEqualTo(429); // a stranger on the same address
    }

    @Test
    void anAddressIsForgottenWhenItsStoreIsFullAgain() throws Exception {
        for (int i = 0; i < 2 * AT_ONCE; i++) {
            ask("1.1.1.1", "/");
        }
        clock.goOn(Duration.ofSeconds(9));
        filter.forgetTheFullOnes();
        assertThat(filter.addresses()).isEqualTo(1);
        clock.goOn(Duration.ofSeconds(1));
        filter.forgetTheFullOnes();
        assertThat(filter.addresses()).isZero();
    }

    @Test
    void manyComputersDoNotFillTheMemory() throws Exception {
        for (int i = 0; i < TooManyRequests.MOST_ADDRESSES + 10; i++) {
            assertThat(ask("computer " + i, "/").getStatus()).isEqualTo(200);
        }
        assertThat(filter.addresses()).isEqualTo(TooManyRequests.MOST_ADDRESSES);
    }

    private MockHttpServletResponse ask(String address, String page) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", page);
        request.setRemoteAddr(address);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (asked, answered) -> reachedTheSite++);
        return response;
    }
}
