package io.github.luigiiorio.jobfinder.login;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/** A login that Google or GitHub accepted, but the site cannot. */
class LoginRefused extends OAuth2AuthenticationException {

    static final String NO_VERIFIED_EMAIL = "no_verified_email";
    static final String NO_ANSWER = "no_answer";

    LoginRefused(String code) {
        super(new OAuth2Error(code));
    }

    LoginRefused(String code, Throwable cause) {
        super(new OAuth2Error(code), cause);
    }
}
