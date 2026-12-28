package io.github.luigiiorio.jobfinder.login;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Gives every page what its top needs: who is looking at it, and if the site is still in beta. */
@ControllerAdvice(annotations = Controller.class)
class VisitorAdvice {

    private final LoginProviders providers;
    private final boolean beta;

    VisitorAdvice(LoginProviders providers, @Value("${jobfinder.beta}") boolean beta) {
        this.providers = providers;
        this.beta = beta;
    }

    /** @param account null without a login */
    record Visitor(LoggedInAccount account, boolean loginPossible) {

        public boolean isLoggedIn() {
            return account != null;
        }
    }

    @ModelAttribute("visitor")
    Visitor visitor(@AuthenticationPrincipal LoggedInAccount account) {
        return new Visitor(account, providers.isLoginPossible());
    }

    @ModelAttribute("beta")
    boolean beta() {
        return beta;
    }
}
