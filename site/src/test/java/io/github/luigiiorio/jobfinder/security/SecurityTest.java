package io.github.luigiiorio.jobfinder.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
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

/** Who can do what, with the settings of the app online. */
@SpringBootTest(properties = "ADMIN_PASSWORD=a-long-password")
@ActiveProfiles("online")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityTest {

    private static final RequestPostProcessor ADMIN = httpBasic("admin", "a-long-password");

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/how-jobfinder-works", "/contact", "/jobs", "/jobfinder.css", "/actuator/health/readiness",
            "/swagger-ui/index.html", "/v3/api-docs"})
    void visitorsReadThePagesWithoutAPassword(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void aWrongAddressIsJustNotFound() throws Exception {
        mockMvc.perform(get("/no-such-page")).andExpect(status().isNotFound());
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
    @ValueSource(strings = {"/analyses", "/companies/failing"})
    void theServicePagesAskForThePassword(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(page).with(httpBasic("admin", "local"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(page).with(ADMIN)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/sync", "/analysis", "/analysis/comparison?models=OPUS", "/a-command-nobody-opened"})
    void theCommandsAskForThePassword(String command) throws Exception {
        mockMvc.perform(post(command)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(command).with(httpBasic("admin", "local"))).andExpect(status().isUnauthorized());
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
        mockMvc.perform(get("/").header("Sec-Fetch-Site", "cross-site")).andExpect(status().isOk()); // a link on LinkedIn
    }

    @Test
    void withoutAPasswordTheAppDoesNotStart() {
        assertThatThrownBy(() -> new SecurityConfiguration().administrator(" ",
                PasswordEncoderFactories.createDelegatingPasswordEncoder())).hasMessageContaining("password");
    }
}
