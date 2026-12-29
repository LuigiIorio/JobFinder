package io.github.luigiiorio.jobfinder.problem;

import java.net.URI;
import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** "Feedback": linked at the top and at the bottom of every page, and in every ad. */
@Controller
class ProblemController {

    static final int LONGEST_MESSAGE = 2000;
    private static final int LONGEST_EMAIL = 254;
    private static final int LONGEST_PAGE = 500;

    private final ProblemReportService reports;

    ProblemController(ProblemReportService reports) {
        this.reports = reports;
    }

    /**
     * @param page the ad, when the visitor comes from one: next to the list the address of the page does not say which ad is open.
     *             Without it the browser says where the visitor was
     */
    @GetMapping("/feedback")
    String form(@RequestParam(required = false) String page, @RequestParam(required = false) String sent, HttpServletRequest request, Model model) {
        model.addAttribute("sent", sent != null);
        return form(null, null, page == null ? pageBefore(request) : pageOfTheSite(page), null, model);
    }

    /** @param website a field that people do not see: only a program fills it in */
    @PostMapping("/feedback")
    String send(@RequestParam(defaultValue = "") String message, @RequestParam(defaultValue = "") String email,
                @RequestParam(required = false) String page, @RequestParam(defaultValue = "") String website,
                HttpServletRequest request, Model model) {
        String text = clean(message);
        String address = clean(email);
        String from = pageOfTheSite(page);
        String problem = whatIsWrong(text, address);
        if (problem == null && website.isEmpty()
                && !reports.save(text, address.isEmpty() ? null : address, from, request.getRemoteAddr(), Instant.now())) {
            problem = "Too many messages right now, so this one was not saved. Please try again later, or write to me: the email is in Contact.";
        }
        return problem == null ? "redirect:/feedback?sent" : form(text, address, from, problem, model);
    }

    private static String form(String message, String email, String page, String problem, Model model) {
        model.addAttribute("message", message);
        model.addAttribute("email", email);
        model.addAttribute("page", page);
        model.addAttribute("problem", problem);
        model.addAttribute("longestMessage", LONGEST_MESSAGE);
        return "feedback";
    }

    /** Null if all is well. */
    private static String whatIsWrong(String message, String email) {
        if (message.isEmpty()) {
            return "Please write what happened, or what you would like.";
        }
        if (message.length() > LONGEST_MESSAGE) {
            return "The text is too long: " + LONGEST_MESSAGE + " characters at most.";
        }
        if (!email.isEmpty() && (email.length() > LONGEST_EMAIL || !email.matches("[^\\s@]+@[^\\s@]+"))) {
            return "The email does not look right. You can also leave it empty.";
        }
        return null;
    }

    /** PostgreSQL refuses a text with the character 0. A browser counts a new line as one character, but sends two. */
    private static String clean(String text) {
        return text.replace("\0", "").replace("\r\n", "\n").strip();
    }

    private static String pageBefore(HttpServletRequest request) {
        try {
            URI before = URI.create(String.valueOf(request.getHeader(HttpHeaders.REFERER)));
            if (!request.getServerName().equalsIgnoreCase(before.getHost())) {
                return null;
            }
            return pageOfTheSite(before.getRawQuery() == null ? before.getRawPath() : before.getRawPath() + "?" + before.getRawQuery());
        } catch (IllegalArgumentException e) {
            return null; // not an address: it does not matter where they were
        }
    }

    /** An address has no spaces and no new lines: with them somebody could write a false line in the log, and send me a false alarm. */
    private static String pageOfTheSite(String page) {
        return page == null || page.length() > LONGEST_PAGE || !page.matches("/[^\\s\\p{Cntrl}]*") ? null : page;
    }
}
