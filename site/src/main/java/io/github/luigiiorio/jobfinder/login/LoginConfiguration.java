package io.github.luigiiorio.jobfinder.login;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/** The pieces of the login with Google and GitHub that Spring lets us choose. */
@Configuration(proxyBeanMethods = false)
class LoginConfiguration {

    private static final Logger log = LoggerFactory.getLogger(LoginConfiguration.class);

    @Bean
    LoginProviders loginProviders(@Value("${jobfinder.login.google.client-id}") String googleId,
                                  @Value("${jobfinder.login.google.client-secret}") String googleSecret,
                                  @Value("${jobfinder.login.github.client-id}") String gitHubId,
                                  @Value("${jobfinder.login.github.client-secret}") String gitHubSecret) {
        Stream<ClientRegistration.Builder> google = StringUtils.hasText(googleId) && StringUtils.hasText(googleSecret)
                ? Stream.of(LoginProviders.google(googleId, googleSecret)) : Stream.empty();
        Stream<ClientRegistration.Builder> gitHub = StringUtils.hasText(gitHubId) && StringUtils.hasText(gitHubSecret)
                ? Stream.of(LoginProviders.gitHub(gitHubId, gitHubSecret)) : Stream.empty();
        LoginProviders providers = new LoginProviders(Stream.concat(google, gitHub)
                .map(ClientRegistration.Builder::build).toArray(ClientRegistration[]::new));
        log.info("Login: {}", providers.isLoginPossible() ? providers.buttons() : "off, there are no keys");
        return providers;
    }

    /** Without time limits, a login could wait forever when Google or GitHub is down. */
    static RestClient.Builder http() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> accessTokenClient() {
        RestClientAuthorizationCodeTokenResponseClient client = new RestClientAuthorizationCodeTokenResponseClient();
        client.setRestClient(http()
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        return client;
    }

    /**
     * How a session becomes bytes in the database (Spring Session looks for this name). What cannot be read any more
     * counts as missing: after an update of the libraries, the worst case is a login to start again, never an error page.
     */
    @Bean
    GenericConversionService springSessionConversionService() {
        GenericConversionService conversions = new GenericConversionService();
        conversions.addConverter(Object.class, byte[].class, new SerializingConverter());
        DeserializingConverter read = new DeserializingConverter(LoginConfiguration.class.getClassLoader());
        Converter<byte[], Object> readOrForget = bytes -> {
            try {
                return read.convert(bytes);
            } catch (RuntimeException e) {
                log.info("Part of a session not readable, ignored: {}", e.toString());
                return null;
            }
        };
        conversions.addConverter(byte[].class, Object.class, readOrForget);
        return conversions;
    }
}
