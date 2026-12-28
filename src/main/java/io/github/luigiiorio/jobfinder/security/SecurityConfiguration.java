package io.github.luigiiorio.jobfinder.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.Assert;

/**
 * Visitors read every page without a login. The commands and the service pages ask for the password of the only
 * administrator. A new command is closed until somebody opens it here: forgetting it is not dangerous.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    @Bean
    SecurityFilterChain security(HttpSecurity http) {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(SecurityConfiguration::isCommandFromAnotherSite).denyAll()
                        .requestMatchers("/analyses", "/analysis/**", "/companies/failing").authenticated()
                        .requestMatchers(HttpMethod.GET).permitAll()
                        .requestMatchers(HttpMethod.HEAD).permitAll()
                        .requestMatchers(HttpMethod.POST, "/filters").permitAll()
                        // Only on my PC: online this page does not exist
                        .requestMatchers(HttpMethod.POST, "/quality-check/judgments/*").permitAll()
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                // The password comes with every request, so no copy of the app has to remember who is logged in
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Without sessions there is no token to compare: isCommandFromAnotherSite does this job
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * The browser remembers the password and would send it even if the command starts from a page of another site.
     * It also says where the command comes from, and a page cannot fake this header.
     */
    private static boolean isCommandFromAnotherSite(HttpServletRequest request) {
        return !HttpMethod.GET.matches(request.getMethod()) && "cross-site".equals(request.getHeader("Sec-Fetch-Site"));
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
