package io.github.luigiiorio.jobfinder.visit;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Every page says here that it was opened (seen.js). A page that is only downloaded, by a health check, by the warm-up or by most
 * bots, does not run the script, so it is not counted. The answer is always the same, whatever happens.
 */
@Controller
@Hidden
class VisitController {

    /** Bots that run the script of a page, like the one of Google. Cubot is a phone. "Claude/" is the browser in the app of Claude, which tries the site. */
    private static final Pattern BOT = Pattern.compile("(?<!cu)bot|claude/|crawl|spider|slurp|headless|preview|lighthouse|monitor|scan|externalhit"
            + "|selenium|puppeteer|playwright|phantom|curl|wget|python|java/|java-http|okhttp|go-http|node", Pattern.CASE_INSENSITIVE);
    private static final Pattern SITE = Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)+");
    private static final int LONGEST_SITE = 100;

    private final VisitQueue queue;
    private final Countries countries;

    VisitController(VisitQueue queue, Countries countries) {
        this.queue = queue;
        this.countries = countries;
    }

    /**
     * @param search  a filter was changed, and the list with these filters is open
     * @param chosen  the filters that were not there before, like "levels:JUNIOR"
     * @param nothing the list has no jobs
     * @param from the name of the site before this one, without the page
     * @param zone the time zone of the browser: it becomes a country here, and is not saved
     */
    @PostMapping("/seen")
    ResponseEntity<Void> seen(@RequestParam(defaultValue = "false") boolean page, @RequestParam(defaultValue = "false") boolean ad,
                              @RequestParam(defaultValue = "false") boolean apply, @RequestParam(defaultValue = "false") boolean search,
                              FilterSettings filters, @RequestParam(defaultValue = "") List<String> chosen,
                              @RequestParam(defaultValue = "false") boolean nothing, @RequestParam(required = false) String from,
                              @RequestParam(required = false) String zone, HttpServletRequest request) {
        String browser = request.getHeader(HttpHeaders.USER_AGENT);
        Search asked = search ? Search.of(filters, chosen, nothing) : null;
        if ((page || ad || apply || asked != null) && isAPerson(browser) && isFromOurPages(request)) {
            queue.add(new Visit(request.getRemoteAddr(), browser, page, ad, apply, asked, site(from, request.getServerName()),
                    countries.of(zone)));
        }
        return ResponseEntity.noContent().build();
    }

    private static boolean isAPerson(String browser) {
        return browser != null && browser.startsWith("Mozilla/") && !BOT.matcher(browser).find();
    }

    /** The administrator has a password in the request. A browser says if another site is asking, and a page cannot fake it. */
    private static boolean isFromOurPages(HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        return request.getHeader(HttpHeaders.AUTHORIZATION) == null && (site == null || site.equals("same-origin"));
    }

    private static String site(String from, String ours) {
        if (from == null || from.length() > LONGEST_SITE) {
            return null;
        }
        String site = withoutWww(from);
        return SITE.matcher(site).matches() && !site.equals(withoutWww(ours)) ? site : null;
    }

    private static String withoutWww(String site) {
        String name = site.toLowerCase(Locale.ROOT);
        return name.startsWith("www.") ? name.substring(4) : name;
    }
}
