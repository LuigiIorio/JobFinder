package io.github.luigiiorio.jobfinder.filter;

import io.github.luigiiorio.jobfinder.account.AccountService;
import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * Where the filters of a visitor are. The ones of a tab are in its address, so two tabs do not change each other. The last ones chosen are
 * saved for the next visit: in the account after a login, otherwise in the browser. Never a mix of the two.
 */
@Component
public class VisitorFilters {

    private final FilterCookie cookie;
    private final AccountService accounts;

    VisitorFilters(FilterCookie cookie, AccountService accounts) {
        this.cookie = cookie;
        this.accounts = accounts;
    }

    /**
     * @param account null without a login
     * @param asked   what Spring reads in the address
     */
    public FilterSettings of(LoggedInAccount account, HttpServletRequest request, FilterSettings asked) {
        FilterSettings inTheAddress = inTheAddress(asked, request);
        return inTheAddress != null ? inTheAddress : saved(account, request);
    }

    /** Null if the address says nothing about the filters. */
    public static FilterSettings inTheAddress(FilterSettings asked, HttpServletRequest request) {
        return request.getParameter("where") == null ? null : asked;
    }

    private FilterSettings saved(LoggedInAccount account, HttpServletRequest request) {
        if (account == null) {
            return cookie.read(cookieOf(request));
        }
        return accounts.filters(account.id()).map(cookie::fromJson).orElse(FilterSettings.NONE);
    }

    /** With a login the browser keeps the filters it had: they come back after the logout. */
    void save(FilterSettings filters, LoggedInAccount account, HttpServletRequest request, HttpServletResponse response) {
        if (account == null) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.write(filters, request.isSecure()).toString());
        } else {
            accounts.changeFilters(account.id(), cookie.toJson(filters));
        }
    }

    /** At the login: only if the account has no filters yet. */
    public void copyToAccount(Long accountId, HttpServletRequest request) {
        if (accounts.filters(accountId).isEmpty()) {
            cookie.readable(cookieOf(request)).ifPresent(filters -> accounts.changeFilters(accountId, cookie.toJson(filters)));
        }
    }

    /** If a filter was ever chosen in this browser, without a login. */
    public static boolean wereChosen(HttpServletRequest request) {
        return cookieOf(request) != null;
    }

    private static String cookieOf(HttpServletRequest request) {
        Cookie found = WebUtils.getCookie(request, FilterCookie.NAME);
        return found == null ? null : found.getValue();
    }
}
