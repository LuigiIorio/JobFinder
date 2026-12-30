package io.github.luigiiorio.jobfinder.login;

import java.io.IOException;
import java.time.Instant;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.filter.VisitorFilters;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/** What happens right after Google or GitHub sends the visitor back. */
@Component
public class LoginResult implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(LoginResult.class);

    private final VisitorFilters visitorFilters;
    private final SavedJobService savedJobs;

    LoginResult(VisitorFilters visitorFilters, SavedJobService savedJobs) {
        this.visitorFilters = visitorFilters;
        this.savedJobs = savedJobs;
    }

    /** The first time the account takes the filters of the browser. Then the job clicked before the login is marked. */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication user) throws IOException {
        Long accountId = ((LoggedInAccount) user.getPrincipal()).id();
        LoginsStarted.forget(request);
        visitorFilters.copyToAccount(accountId, request);
        String pageBefore = PageBeforeLogin.take(request);
        PendingMark pending = PendingMark.of(request);
        if (pending == null) {
            response.sendRedirect(pageBefore);
            return;
        }
        savedJobs.mark(accountId, pending.postingIds(), pending.status(), Instant.now());
        PendingMark.forget(request);
        response.sendRedirect(pending.returnTo());
    }

    /** The site goes on without a login. What was waiting stays there, so the visitor can just try again. */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException problem) throws IOException {
        String code = problem instanceof OAuth2AuthenticationException refused ? refused.getError().getErrorCode() : "unknown";
        response.sendRedirect("/login?problem=" + switch (code) {
            case "access_denied" -> "cancelled";
            case LoginRefused.NO_VERIFIED_EMAIL -> "email";
            default -> {
                log.warn("Login failed: {} {}", code, problem.getMessage());
                yield "failed";
            }
        });
    }
}
