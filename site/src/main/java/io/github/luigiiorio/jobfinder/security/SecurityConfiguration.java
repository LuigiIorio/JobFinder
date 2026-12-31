package io.github.luigiiorio.jobfinder.security;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.login.AccountSession;
import io.github.luigiiorio.jobfinder.login.KnownProviders;
import io.github.luigiiorio.jobfinder.login.LoginsStarted;
import io.github.luigiiorio.jobfinder.login.LoginProviders;
import io.github.luigiiorio.jobfinder.login.LoginResult;
import io.github.luigiiorio.jobfinder.login.LoginService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.Assert;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Two separate doors. The site: everybody reads it without a login, and a login with Google or GitHub is needed only to save.
 * The commands and the service pages: only the administrator, with the password.
 * A new command is behind the second door on its own, and a user of the site can never start one. A new page is public: if it must
 * not be, it goes in SERVICE_PAGES, and SecurityTest fails until somebody decides.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    /**
     * What a page can load and run: only what comes from this site. If the code of somebody else ever got into a page, the browser
     * would not run it. Styles can also be inside the page: the API docs and the chart of the visits need it. A form can end on
     * another site, because Apply without the script goes on to the ad.
     */
    private static final String ONLY_OURS = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
            + "font-src 'self'; connect-src 'self'; form-action 'self' https:; base-uri 'none'; frame-ancestors 'none'";

    private static final RequestMatcher SERVICE_PAGES = paths(null, "/analyses", "/companies/failing", "/problem-reports", "/visits",
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml");
    private static final RequestMatcher READS = request -> List.of("GET", "HEAD").contains(request.getMethod());
    private static final RequestMatcher ACTIONS_OF_THE_SITE = paths(HttpMethod.POST,
            "/filters", "/welcome/close", "/postings/*/mark", "/postings/*/apply", "/postings/*/unmark", "/postings/hide-all", "/postings/show-all",
            "/logout", "/account/delete", "/feedback", "/seen", "/script-error");

    @Bean
    @Order(1)
    SecurityFilterChain site(HttpSecurity http, AccountSession session, LoginProviders providers, LoginService login, LoginResult result) {
        XorCsrfTokenRequestAttributeHandler csrfToken = new XorCsrfTokenRequestAttributeHandler();
        // The token is made before the page is written: in the middle of a long page it is too late to send its cookie
        csrfToken.setCsrfRequestAttributeName(null);
        return http
                .securityMatcher(request -> READS.matches(request) && !SERVICE_PAGES.matches(request)
                        || ACTIONS_OF_THE_SITE.matches(request))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/my-jobs", "/account", "/account/delete").authenticated()
                        .anyRequest().permitAll())
                .oauth2Login(oauth2 -> oauth2
                        .loginPage("/login")
                        .clientRegistrationRepository(providers)
                        .authorizationEndpoint(start -> start.authorizationRequestRepository(new LoginsStarted())
                                .authorizationRequestResolver(new KnownProviders(providers)))
                        .userInfoEndpoint(person -> person.oidcUserService(login::google).userService(login::gitHub))
                        .successHandler(result)
                        .failureHandler(result))
                .logout(logout -> logout.logoutSuccessUrl("/"))
                .securityContext(context -> context.securityContextRepository(session))
                // After a login the visitor goes back to the job they clicked (PendingMark), or to the page they were on (PageBeforeLogin)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(SecurityConfiguration::headers)
                // The token of the forms is in a cookie: who only reads does not need a session in the database
                .csrf(csrf -> csrf.csrfTokenRepository(new CookieCsrfTokenRepository()).csrfTokenRequestHandler(csrfToken)
                        // They save nothing in the name of the visitor, and a script cannot read the token (VisitController, ScriptErrorController)
                        .ignoringRequestMatchers("/seen", "/script-error"))
                // A page left open too long, or a form sent by another site: nothing is saved, and the page says so
                .exceptionHandling(refused -> refused.accessDeniedHandler((request, response, e) -> response.sendRedirect(expired(request))))
                .build();
    }

    /** With the filters of the page that sent it: another tab can have others. */
    private static String expired(HttpServletRequest request) {
        // The second click of a double click, or another tab: who is already out only wanted this
        if (request.getRequestURI().equals("/logout") && SecurityContextHolder.getContext().getAuthentication() == null) {
            return "/";
        }
        UriComponentsBuilder address = UriComponentsBuilder.fromPath("/").queryParam("expired").encode();
        if (request.getParameter("where") != null) {
            for (String field : List.of("where", "countries", "cities", "levels", "languages", "workModes", "relocation")) {
                String[] values = request.getParameterValues(field);
                if (values != null) {
                    address.queryParam(field, "{" + field + "}").uriVariables(Map.of(field, String.join(",", values)));
                }
            }
        }
        return address.toUriString();
    }

    @Bean
    @Order(2)
    SecurityFilterChain commands(HttpSecurity http) {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(SecurityConfiguration::isCommandFromAnotherSite).denyAll()
                        .anyRequest().hasRole("ADMIN"))
                .httpBasic(Customizer.withDefaults())
                .addFilterBefore(new WrongPasswords(), BasicAuthenticationFilter.class)
                .headers(SecurityConfiguration::headers)
                // The password comes with every request, so no copy of the app has to remember who is logged in
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Without sessions there is no token to compare: isCommandFromAnotherSite does this job
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    private static void headers(HeadersConfigurer<HttpSecurity> headers) {
        headers.contentSecurityPolicy(policy -> policy.policyDirectives(ONLY_OURS))
                // The other sites know that the visitor comes from here, not from which page
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .permissionsPolicyHeader(permissions -> permissions.policy("camera=(), microphone=(), geolocation=()"));
    }

    /**
     * The browser remembers the password and would send it even if the command starts from a page of another site.
     * It also says where the command comes from, and a page cannot fake this header.
     */
    private static boolean isCommandFromAnotherSite(HttpServletRequest request) {
        return !HttpMethod.GET.matches(request.getMethod()) && "cross-site".equals(request.getHeader("Sec-Fetch-Site"));
    }

    /** @param method null for all */
    private static RequestMatcher paths(HttpMethod method, String... patterns) {
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        return new OrRequestMatcher(List.of(patterns).stream().map(pattern -> (RequestMatcher) paths.matcher(method, pattern)).toList());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Without a password the app does not start. */
    @Bean
    UserDetailsService administrator(@Value("${jobfinder.admin.password}") String password, PasswordEncoder encoder) {
        Assert.hasText(password, "The password of the administrator is missing (jobfinder.admin.password)");
        return new InMemoryUserDetailsManager(
                User.withUsername("admin").password(encoder.encode(password)).roles("ADMIN").build());
    }
}
