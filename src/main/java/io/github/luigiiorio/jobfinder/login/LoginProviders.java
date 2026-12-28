package io.github.luigiiorio.jobfinder.login;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.account.LoginProvider;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/**
 * Google and GitHub, each one only if its keys are there. Without any key the site works as before: no login, and no
 * buttons to mark the jobs.
 */
public class LoginProviders implements ClientRegistrationRepository {

    private final List<ClientRegistration> registrations;

    public LoginProviders(ClientRegistration... registrations) {
        this.registrations = List.of(registrations);
    }

    /** Asks for who the user is, the email and the name. */
    static ClientRegistration.Builder google(String clientId, String clientSecret) {
        return CommonOAuth2Provider.GOOGLE.getBuilder(idOf(LoginProvider.GOOGLE)).clientId(clientId).clientSecret(clientSecret);
    }

    /** Asks only to read the emails: the number and the name are public. */
    static ClientRegistration.Builder gitHub(String clientId, String clientSecret) {
        return CommonOAuth2Provider.GITHUB.getBuilder(idOf(LoginProvider.GITHUB)).scope("user:email")
                .clientId(clientId).clientSecret(clientSecret);
    }

    /** It is part of the address written in the settings of Google and GitHub: /login/oauth2/code/google. */
    private static String idOf(LoginProvider provider) {
        return provider.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public ClientRegistration findByRegistrationId(String id) {
        return registrations.stream().filter(registration -> registration.getRegistrationId().equals(id)).findFirst().orElse(null);
    }

    public boolean isLoginPossible() {
        return !registrations.isEmpty();
    }

    /** The buttons of the login page. */
    List<Button> buttons() {
        return Arrays.stream(LoginProvider.values()).filter(provider -> findByRegistrationId(idOf(provider)) != null)
                .map(provider -> new Button(provider.getLabel(), "/oauth2/authorization/" + idOf(provider))).toList();
    }

    record Button(String label, String address) {
    }
}
