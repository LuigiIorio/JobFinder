package io.github.luigiiorio.jobfinder.problem;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * A script of ours broke in the browser of a visitor (errors.js). It becomes an ERROR in the log, and the ERROR sends me an email.
 * Nothing is saved about the visitor. The same error is written once until the site starts again, however many visitors have it: a
 * mistake in the filters must be one email and not a hundred. Anybody can write here, so the new ones in a day are few.
 */
@Controller
@Hidden
class ScriptErrorController {

    static final int MOST_IN_A_DAY = 20;

    private static final Logger log = LoggerFactory.getLogger(ScriptErrorController.class);
    private static final Pattern OUR_FILE = Pattern.compile("/[a-z-]{1,40}\\.(js|css)");
    private static final Pattern PAGE = Pattern.compile("/[\\w/-]{0,80}");
    private static final int LONGEST = 200;

    private final Set<String> known = new HashSet<>();
    private LocalDate day;
    private int newToday;

    private final Clock clock;

    @Autowired
    ScriptErrorController() {
        this(Clock.systemUTC());
    }

    ScriptErrorController(Clock clock) {
        this.clock = clock;
    }

    @PostMapping("/script-error")
    ResponseEntity<Void> scriptError(@RequestParam String what, @RequestParam String file, @RequestParam int line, @RequestParam String page,
                                     HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        String browser = request.getHeader(HttpHeaders.USER_AGENT);
        if (OUR_FILE.matcher(file).matches() && PAGE.matcher(page).matches() && (site == null || site.equals("same-origin"))
                && browser != null && browser.startsWith("Mozilla/") && isNew(file + line)) {
            // On one line, so nobody can write a false line in the log
            String said = what.replaceAll("[^\\x20-\\x7E]", " ");
            log.error("A script broke in a browser: {} line {}, page {}: {}", file, line, page, said.substring(0, Math.min(said.length(), LONGEST)));
        }
        return ResponseEntity.noContent().build();
    }

    private synchronized boolean isNew(String error) {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            newToday = 0;
        }
        if (newToday == MOST_IN_A_DAY || !known.add(error)) {
            return false;
        }
        newToday++;
        return true;
    }
}
