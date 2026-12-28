package io.github.luigiiorio.jobfinder.login;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.stereotype.Component;

/** Spring would keep the permissions given by Google and GitHub, to use them later. The site never needs them again. */
@Component
class NoTokensKept implements OAuth2AuthorizedClientRepository {

    @Override
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registrationId, Authentication user, HttpServletRequest request) {
        return null;
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication user, HttpServletRequest request,
                                     HttpServletResponse response) {
        // nothing to keep
    }

    @Override
    public void removeAuthorizedClient(String registrationId, Authentication user, HttpServletRequest request,
                                       HttpServletResponse response) {
        // nothing was kept
    }
}
