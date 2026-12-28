package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.login.PendingMark;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobService;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Marks a job as applied or hidden, takes the mark away, and shows the marked ones. */
@Controller
class MarkController {

    /** The page with the button that was clicked. The browser says only its name, never an address. */
    enum From {
        LIST, POSTING, MY_JOBS;

        /** @param days the period chosen in the list, null for all. page: which page of the list */
        private String addressAfter(Long postingId, Integer days, Integer page, boolean marked) {
            return switch (this) {
                // Back to the same point of the list: there is the job again, or one line that says it was marked
                case LIST -> ListAddress.of(days, page)
                        .queryParamIfPresent("marked", Optional.ofNullable(marked ? postingId : null)).fragment("job-" + postingId).toUriString();
                case POSTING -> "/postings/" + postingId;
                case MY_JOBS -> "/my-jobs";
            };
        }
    }

    private final SavedJobService savedJobs;
    private final MarksService marks;

    MarkController(SavedJobService savedJobs, MarksService marks) {
        this.savedJobs = savedJobs;
        this.marks = marks;
    }

    /** Without a login the job waits: it is marked as soon as the visitor is logged in. */
    @PostMapping("/postings/{id}/mark")
    String mark(@PathVariable Long id, @RequestParam SavedJobStatus status, @RequestParam From from,
                @RequestParam(required = false) Integer days, @RequestParam(required = false) Integer page,
                @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request) {
        PostingName posting = marks.name(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String next = from.addressAfter(id, days, page, true);
        if (account == null) {
            new PendingMark(id, status, posting.title(), next).keep(request);
            return "redirect:/login";
        }
        savedJobs.mark(account.id(), id, status, Instant.now());
        return "redirect:" + next;
    }

    /**
     * Apply without the script of the page: this answer is in a new tab, so it goes on to the ad. It opens also if the login
     * has ended in the meantime, because nobody needs an account to apply.
     */
    @PostMapping("/postings/{id}/apply")
    ResponseEntity<Void> apply(@PathVariable Long id, @AuthenticationPrincipal LoggedInAccount account) {
        PostingName posting = marks.name(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (account != null) {
            savedJobs.mark(account.id(), id, SavedJobStatus.APPLIED, Instant.now());
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).header(HttpHeaders.LOCATION, posting.url()).build();
    }

    @PostMapping("/postings/{id}/unmark")
    String unmark(@PathVariable Long id, @RequestParam From from, @RequestParam(required = false) Integer days,
                  @RequestParam(required = false) Integer page, @AuthenticationPrincipal LoggedInAccount account) {
        if (account == null) {
            return "redirect:/login"; // the login ended while the page was open
        }
        savedJobs.unmark(account.id(), id);
        return "redirect:" + from.addressAfter(id, days, page, false);
    }

    @GetMapping("/my-jobs")
    String myJobs(@AuthenticationPrincipal LoggedInAccount account, Model model) {
        Marks mine = marks.of(account);
        model.addAttribute("applied", mine.with(SavedJobStatus.APPLIED));
        model.addAttribute("hidden", mine.with(SavedJobStatus.HIDDEN));
        return "my-jobs";
    }
}
