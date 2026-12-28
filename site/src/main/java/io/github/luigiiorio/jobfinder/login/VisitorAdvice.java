package io.github.luigiiorio.jobfinder.login;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Gives every page who is looking at it: the links at the top depend on it. */
@ControllerAdvice(annotations = Controller.class)
class VisitorAdvice {

    private final LoginProviders providers;

    VisitorAdvice(LoginProviders providers) {
        this.providers = providers;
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
}
