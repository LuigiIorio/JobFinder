package io.github.luigiiorio.jobfinder.login;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/** Starts a login only with Google or GitHub. Any other name in the address is a page that does not exist, not an error of ours. */
public class KnownProviders implements OAuth2AuthorizationRequestResolver {

    private static final String ADDRESS = "/oauth2/authorization/";

    private final LoginProviders providers;
    private final OAuth2AuthorizationRequestResolver spring;

    public KnownProviders(LoginProviders providers) {
        this.providers = providers;
        this.spring = new DefaultOAuth2AuthorizationRequestResolver(providers, ADDRESS.substring(0, ADDRESS.length() - 1));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith(ADDRESS) && providers.findByRegistrationId(path.substring(ADDRESS.length())) == null ? null : spring.resolve(request);
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String provider) {
        return providers.findByRegistrationId(provider) == null ? null : spring.resolve(request, provider);
    }
}
