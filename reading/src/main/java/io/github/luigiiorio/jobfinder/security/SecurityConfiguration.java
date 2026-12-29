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
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.util.Assert;

/**
 * Only the administrator, with the password: everything here spends money or shows service data.
 * What is not listed here is behind the password: forgetting a new command is not dangerous.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    @Bean
    SecurityFilterChain commands(HttpSecurity http) {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(SecurityConfiguration::isCommandFromAnotherSite).denyAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        // Only on my PC: online this page does not exist
                        .requestMatchers(HttpMethod.GET, "/quality-check/**", "/jobfinder.css").permitAll()
                        .requestMatchers(HttpMethod.POST, "/quality-check/judgments/*").permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .httpBasic(Customizer.withDefaults())
                .addFilterBefore(new WrongPasswords(), BasicAuthenticationFilter.class)
                // The password comes with every request, so nobody has to remember who is logged in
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

    /** Without a password the service does not start. */
    @Bean
    UserDetailsService administrator(@Value("${jobfinder.admin.password}") String password, PasswordEncoder encoder) {
        Assert.hasText(password, "The password of the administrator is missing (jobfinder.admin.password)");
        return new InMemoryUserDetailsManager(
                User.withUsername("admin").password(encoder.encode(password)).roles("ADMIN").build());
    }
}
