package io.github.luigiiorio.jobfinder.security;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class WrongPasswordsTest {

    private Instant now = Instant.parse("2027-01-04T10:00:00Z");
    private final WrongPasswords filter = new WrongPasswords(new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    });

    @Test
    void afterTenWrongPasswordsTheComputerWaits() throws Exception {
        for (int i = 0; i < WrongPasswords.MOST; i++) {
            assertThat(ask("1.1.1.1", true, 401)).isEqualTo(401);
        }
        assertThat(ask("1.1.1.1", true, 200)).isEqualTo(429); // not even checked
        assertThat(ask("2.2.2.2", true, 200)).isEqualTo(200); // me, from another computer
        assertThat(ask("1.1.1.1", false, 200)).isEqualTo(200); // the pages without a password stay open

        now = now.plus(WrongPasswords.WAIT);
        assertThat(ask("1.1.1.1", true, 200)).isEqualTo(200);
    }

    @Test
    void theRightPasswordStartsTheCountAgain() throws Exception {
        for (int i = 0; i < 5 * WrongPasswords.MOST; i++) {
            assertThat(ask("1.1.1.1", true, i % 5 == 4 ? 200 : 401)).isNotEqualTo(429);
        }
    }

    private int ask(String address, boolean password, int answer) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/visits");
        request.setRemoteAddr(address);
        if (password) {
            request.addHeader("Authorization", "Basic eDp5");
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (asked, answered) -> ((HttpServletResponse) answered).setStatus(answer));
        return response.getStatus();
    }
}
