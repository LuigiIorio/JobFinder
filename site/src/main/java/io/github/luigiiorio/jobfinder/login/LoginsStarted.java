package io.github.luigiiorio.jobfinder.login;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Collections;
import java.util.List;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/**
 * The logins that wait for the answer of Google or GitHub, in the session. Spring keeps only the last one, so with a login started in two
 * tabs the first tab failed. Here each one has its own place, by the number that comes back with the answer.
 */
public class LoginsStarted implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private static final String NAME = "loginStarted.";
    private static final int MOST = 5;

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String state = request.getParameter("state");
        return session != null && state != null && session.getAttribute(NAME + state) instanceof OAuth2AuthorizationRequest started ? started : null;
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest started, HttpServletRequest request, HttpServletResponse response) {
        if (started == null) {
            removeAuthorizationRequest(request, response);
            return;
        }
        if (names(request).size() >= MOST) {
            forget(request);
        }
        request.getSession().setAttribute(NAME + started.getState(), started);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request, HttpServletResponse response) {
        OAuth2AuthorizationRequest started = loadAuthorizationRequest(request);
        if (started != null) {
            request.getSession().removeAttribute(NAME + started.getState());
        }
        return started;
    }

    /** After a login the others are not needed. */
    static void forget(HttpServletRequest request) {
        names(request).forEach(name -> request.getSession().removeAttribute(name));
    }

    private static List<String> names(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? List.of() : Collections.list(session.getAttributeNames()).stream().filter(name -> name.startsWith(NAME)).toList();
    }
}
