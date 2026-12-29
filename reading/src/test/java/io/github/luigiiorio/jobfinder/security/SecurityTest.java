package io.github.luigiiorio.jobfinder.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Who can do what, with the settings of the reading online. */
@SpringBootTest(properties = "ADMIN_PASSWORD=a-long-password")
@ActiveProfiles("online")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityTest {

    private static final RequestPostProcessor ADMIN = httpBasic("admin", "a-long-password");

    @Autowired
    MockMvc mockMvc;

    /** The load balancer asks without a password. */
    @Test
    void theLoadBalancerCanAskIfItIsReady() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    /** Every check of a password is slow on purpose, so many wrong ones together would keep the service busy. */
    @Test
    void afterTenWrongPasswordsTheComputerHasToWait() throws Exception {
        RequestPostProcessor stranger = request -> {
            request.setRemoteAddr("203.0.113.7");
            return request;
        };
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(get("/analysis/blocks").with(stranger).with(httpBasic("admin", "wrong"))).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/analysis/blocks").with(stranger).with(ADMIN)).andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/analysis/blocks").with(ADMIN)).andExpect(status().isOk()); // from another computer
    }

    /** The page of the quality check is only on my PC, and nobody can save anything there. */
    @Test
    void theQualityCheckIsNotOnline() throws Exception {
        mockMvc.perform(get("/quality-check")).andExpect(status().isNotFound());
        mockMvc.perform(get("/quality-check/1")).andExpect(status().isNotFound());
        mockMvc.perform(post("/quality-check/judgments/1")).andExpect(status().isNotFound());
        mockMvc.perform(post("/quality-check/readings?maxDollars=1").with(ADMIN)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/analysis", "/analysis/comparison?models=OPUS", "/analysis/blocks", "/a-command-nobody-opened"})
    void theCommandsAskForThePassword(String command) throws Exception {
        mockMvc.perform(post(command)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(command).with(httpBasic("admin", "local"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(command)).andExpect(status().isUnauthorized());
    }

    /** limit=0: a round that reads nothing, so it costs nothing. */
    @Test
    void onlineNotEvenThePasswordRaisesTheDailyLimit() throws Exception {
        mockMvc.perform(post("/analysis?limit=0").with(ADMIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.analyzed").value(0));
        mockMvc.perform(post("/analysis?limit=0&dailyLimit=1000").with(ADMIN)).andExpect(status().isBadRequest());
    }

    /** The browser adds the password on its own: a page of another site must not use it. */
    @Test
    void anotherSiteCannotStartACommandInMyBrowser() throws Exception {
        mockMvc.perform(post("/analysis?limit=0").with(ADMIN).header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
    }

    @Test
    void withoutAPasswordTheServiceDoesNotStart() {
        assertThatThrownBy(() -> new SecurityConfiguration().administrator(" ",
                PasswordEncoderFactories.createDelegatingPasswordEncoder())).hasMessageContaining("password");
    }
}
