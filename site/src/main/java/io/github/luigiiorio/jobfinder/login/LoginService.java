package io.github.luigiiorio.jobfinder.login;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.account.AccountService;
import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.account.LoginProvider;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * From what Google or GitHub says about a person to an account of the site. Only number, email and name are read, and the
 * permission they give is used once and thrown away.
 */
@Service
public class LoginService {

    private static final ParameterizedTypeReference<Map<String, Object>> PERSON = new ParameterizedTypeReference<>() {
    };
    private static final ParameterizedTypeReference<List<GitHubEmail>> EMAILS = new ParameterizedTypeReference<>() {
    };

    private final AccountService accounts;
    private final RestClient http = LoginConfiguration.http().build();

    LoginService(AccountService accounts) {
        this.accounts = accounts;
    }

    /** Google writes everything in the answer to the login, signed: no other call. */
    public LoggedInAccount google(OidcUserRequest request) {
        OidcIdToken person = request.getIdToken();
        if (!StringUtils.hasText(person.getEmail()) || !Boolean.TRUE.equals(person.getEmailVerified())) {
            throw new LoginRefused(LoginRefused.NO_VERIFIED_EMAIL);
        }
        return account(LoginProvider.GOOGLE, person.getSubject(), person.getEmail(), person.getFullName());
    }

    /** GitHub needs two calls: one for the person, one for the emails, because the public one can be empty. */
    public LoggedInAccount gitHub(OAuth2UserRequest request) {
        String address = request.getClientRegistration().getProviderDetails().getUserInfoEndpoint().getUri();
        String permission = request.getAccessToken().getTokenValue();
        try {
            Map<String, Object> person = ask(address, permission, PERSON);
            // Only the main one, and only if it is verified
            String email = ask(address + "/emails", permission, EMAILS).stream()
                    .filter(mine -> mine.primary() && mine.verified()).map(GitHubEmail::email).findFirst()
                    .orElseThrow(() -> new LoginRefused(LoginRefused.NO_VERIFIED_EMAIL));
            Object name = person.get("name"); // many people leave it empty: the user name is always there
            return account(LoginProvider.GITHUB, person.get("id").toString(), email,
                    name == null ? person.get("login").toString() : name.toString());
        } catch (RestClientException e) {
            throw new LoginRefused(LoginRefused.NO_ANSWER, e);
        }
    }

    record GitHubEmail(String email, boolean primary, boolean verified) {
    }

    private <T> T ask(String address, String permission, ParameterizedTypeReference<T> type) {
        T answer = http.get().uri(address).headers(headers -> headers.setBearerAuth(permission)).retrieve().body(type);
        if (answer == null) {
            throw new RestClientException("Empty answer from " + address);
        }
        return answer;
    }

    private LoggedInAccount account(LoginProvider provider, String subject, String email, String name) {
        String readable = name == null ? "" : name.replaceAll("\\p{Cntrl}", "").strip(); // PostgreSQL refuses the character 0
        String shown = readable.isEmpty() ? email.substring(0, email.indexOf('@')) : readable;
        try {
            return accounts.login(provider, subject, email, shown, Instant.now());
        } catch (DataIntegrityViolationException e) {
            // Two first logins at the same moment: the other one has just created the account, so now it is there
            return accounts.login(provider, subject, email, shown, Instant.now());
        }
    }
}
