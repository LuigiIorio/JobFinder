package io.github.luigiiorio.jobfinder.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Who can do what, with the settings of the app online. */
@SpringBootTest(properties = "ADMIN_PASSWORD=a-long-password")
@ActiveProfiles("online")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityTest {

    private static final RequestPostProcessor ADMIN = httpBasic("admin", "a-long-password");

    @Autowired
    MockMvc mockMvc;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/how-jobfinder-works", "/contact", "/feedback", "/jobfinder.css", "/theme.js", "/actuator/health/readiness"})
    void visitorsReadThePagesWithoutAPassword(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    /** Every check of a password is slow on purpose, so many wrong ones together would keep the service busy. */
    @Test
    void afterTenWrongPasswordsTheComputerHasToWait() throws Exception {
        RequestPostProcessor stranger = request -> {
            request.setRemoteAddr("203.0.113.7");
            return request;
        };
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(get("/visits").with(stranger).with(httpBasic("admin", "wrong"))).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/visits").with(stranger).with(ADMIN)).andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/visits").with(ADMIN)).andExpect(status().isOk()); // from another computer
    }

    /** The real limits of the site: 1,200 requests at once, and a long answer counts as 20. */
    @Test
    void whoAsksTooManyPagesHasToWait() throws Exception {
        RequestPostProcessor stranger = request -> {
            request.setRemoteAddr("203.0.113.8");
            return request;
        };
        for (int i = 0; i < 60; i++) {
            mockMvc.perform(get("/preview.png").with(stranger)).andExpect(status().isOk());
        }
        int answer = 200;
        for (int i = 0; i < 1200 && answer == 200; i++) { // some requests came back in the meantime
            answer = mockMvc.perform(get("/preview.png").with(stranger)).andReturn().getResponse().getStatus();
        }
        assertThat(answer).isEqualTo(429);
        mockMvc.perform(get("/preview.png")).andExpect(status().isOk()); // from another computer
    }

    /** A new page is public on its own: this test fails until somebody decides, here or in SERVICE_PAGES. */
    @Test
    void everyPageIsPublicOnPurpose() {
        Set<String> pages = mappings.getHandlerMethods().entrySet().stream()
                .filter(page -> page.getValue().getBeanType().getPackageName().startsWith("io.github.luigiiorio"))
                .filter(page -> page.getKey().getMethodsCondition().getMethods().isEmpty()
                        || page.getKey().getMethodsCondition().getMethods().contains(RequestMethod.GET))
                .flatMap(page -> page.getKey().getPatternValues().stream()).collect(Collectors.toSet());
        assertThat(pages).containsExactlyInAnyOrder("/", "/cities", "/cities/known", "/jobs", "/jobs/{address}", "/postings/{id}", "/postings/{id}/panel", "/postings/{id}/original", "/login", "/how-jobfinder-works",
                "/contact", "/feedback", "/privacy",
                "/my-jobs", "/account", // with a login
                "/analyses", "/companies/failing", "/problem-reports", "/visits"); // with the password
    }

    /** If the code of somebody else gets into a page, the browser must not run it. */
    @ParameterizedTest
    @ValueSource(strings = {"/", "/swagger-ui/index.html", "/visits", "/no-such-page"})
    void aPageRunsOnlyOurScripts(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(header().string("Content-Security-Policy", allOf(containsString("default-src 'none'"),
                        containsString("script-src 'self';"), containsString("frame-ancestors 'none'"))))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"));
    }

    @Test
    void aWrongAddressIsJustNotFound() throws Exception {
        // Nobody needs the list of the technical pages
        for (String address : List.of("/no-such-page", "/jobs/no-such-list", "/actuator", "/oauth2/authorization/facebook")) {
            mockMvc.perform(get(address)).andExpect(status().isNotFound());
        }
        // The whole list as data is not there any more: this is a page, with only the numbers
        mockMvc.perform(get("/jobs")).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    /** The notes for who reads the code stay on the server. */
    @ParameterizedTest
    @ValueSource(strings = {"/", "/how-jobfinder-works", "/contact", "/feedback", "/privacy", "/login"})
    void thePagesHaveNoCommentsInside(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(content().string(not(containsString("<!--"))));
    }

    /** The commands are in the reading: here they do not exist, not even with the password. */
    @ParameterizedTest
    @ValueSource(strings = {"/sync", "/analysis", "/a-command-nobody-opened"})
    void thereAreNoCommandsHere(String command) throws Exception {
        mockMvc.perform(post(command)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(command).with(httpBasic("admin", "local"))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(command).with(ADMIN)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/analyses", "/companies/failing", "/problem-reports", "/visits", "/swagger-ui/index.html", "/v3/api-docs"})
    void theServicePagesAskForThePassword(String page) throws Exception {
        mockMvc.perform(get(page)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(page).with(httpBasic("admin", "local"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(page).with(ADMIN)).andExpect(status().isOk());
    }

    /** The browser adds the password on its own: a page of another site must not use it. */
    @Test
    void anotherSiteCannotStartACommandInMyBrowser() throws Exception {
        mockMvc.perform(post("/a-command").with(ADMIN).header("Sec-Fetch-Site", "cross-site")).andExpect(status().isForbidden());
        mockMvc.perform(get("/").header("Sec-Fetch-Site", "cross-site")).andExpect(status().isOk()); // a link on LinkedIn
    }

    @Test
    void withoutAPasswordTheAppDoesNotStart() {
        assertThatThrownBy(() -> new SecurityConfiguration().administrator(" ",
                PasswordEncoderFactories.createDelegatingPasswordEncoder())).hasMessageContaining("password");
    }
}
