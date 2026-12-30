package io.github.luigiiorio.jobfinder.login;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;

/**
 * Where "Log in" was clicked, when that page shows something of its own: an ad, or the list of a city. After the login the visitor goes
 * back there. From the other pages they go to the home page, with the filters of their account.
 */
final class PageBeforeLogin {

    private static final String NAME = "pageBeforeLogin";
    private static final Pattern ON_ITS_OWN = Pattern.compile("https?://[^/]+(/jobs(?:/[a-z-]+)?|/postings/\\d{1,18})(?:[?#].*)?");
    /** Only the ad, without the filters of the address: after the login the ones of the account count. */
    private static final Pattern NEXT_TO_THE_LIST = Pattern.compile("https?://[^/]+/\\?(?:[^#]*&)?(job=\\d{1,18})(?:[&#].*)?");
    private static final Pattern LOGIN = Pattern.compile("https?://[^/]+/login(?:[?#].*)?");

    private PageBeforeLogin() {
    }

    /** The browser says the page it comes from. Only its path is kept, and only if it is one of these: never the address of another site. */
    static void keep(HttpServletRequest request) {
        String from = request.getHeader(HttpHeaders.REFERER);
        if (from != null && LOGIN.matcher(from).matches()) {
            return; // "Log in" clicked again
        }
        String page = from == null ? null : pageOf(from);
        HttpSession session = request.getSession(page != null); // who only reads has no session in the database
        if (page != null) {
            session.setAttribute(NAME, page);
        } else if (session != null) {
            session.removeAttribute(NAME);
        }
    }

    /** The page to open after the login. */
    static String take(HttpServletRequest request) {
        HttpSession session = request.getSession();
        String page = (String) session.getAttribute(NAME);
        session.removeAttribute(NAME);
        return page == null ? "/" : page;
    }

    private static String pageOf(String from) {
        Matcher onItsOwn = ON_ITS_OWN.matcher(from);
        if (onItsOwn.matches()) {
            return onItsOwn.group(1);
        }
        Matcher nextToTheList = NEXT_TO_THE_LIST.matcher(from);
        return nextToTheList.matches() ? "/?" + nextToTheList.group(1) : null;
    }
}
