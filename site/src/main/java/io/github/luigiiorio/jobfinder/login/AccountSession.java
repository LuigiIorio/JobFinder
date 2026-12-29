package io.github.luigiiorio.jobfinder.login;

import java.time.Duration;
import java.util.Set;
import java.time.Instant;

import io.github.luigiiorio.jobfinder.account.AccountService;
import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/**
 * Remembers who is logged in. The session, in PostgreSQL, has only the number of the account, and the account is read again
 * for every page. So an update of the app logs nobody out, and a deleted account is out everywhere at once.
 */
@Component
public class AccountSession implements SecurityContextRepository {

    private static final String ACCOUNT_ID = "accountId";
    private static final Set<String> WITHOUT_DATABASE = Set.of("/how-jobfinder-works", "/contact", "/privacy", "/feedback");

    private final AccountService accounts;
    private final Duration loggedInFor;

    AccountSession(AccountService accounts, @Value("${jobfinder.login.lasts}") Duration loggedInFor) {
        this.accounts = accounts;
        this.loggedInFor = loggedInFor;
    }

    /** Without the database these pages open anyway, as for a visitor without a login: they use it only for the links at the top. */
    @Override
    public SecurityContext loadContext(HttpRequestResponseHolder holder) {
        try {
            return whoIsLoggedIn(holder);
        } catch (DataAccessException | TransactionException e) {
            if (WITHOUT_DATABASE.contains(holder.getRequest().getRequestURI())) {
                return SecurityContextHolder.createEmptyContext();
            }
            throw e;
        }
    }

    private SecurityContext whoIsLoggedIn(HttpRequestResponseHolder holder) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        HttpSession session = holder.getRequest().getSession(false);
        if (session != null && session.getAttribute(ACCOUNT_ID) instanceof Long id) {
            accounts.visit(id, Instant.now()).ifPresent(account -> context.setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(account, null, account.getAuthorities())));
        }
        return context;
    }

    @Override
    public void saveContext(SecurityContext context, HttpServletRequest request, HttpServletResponse response) {
        if (context.getAuthentication() != null && context.getAuthentication().getPrincipal() instanceof LoggedInAccount account) {
            HttpSession session = request.getSession();
            session.setAttribute(ACCOUNT_ID, account.id());
            session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, account.getName());
            // From the last visit. Before the login a session lasts only a few minutes (spring.session.timeout)
            session.setMaxInactiveInterval((int) loggedInFor.toSeconds());
        } else if (request.getSession(false) != null) {
            request.getSession(false).removeAttribute(ACCOUNT_ID);
        }
    }

    @Override
    public boolean containsContext(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(ACCOUNT_ID) != null;
    }
}
