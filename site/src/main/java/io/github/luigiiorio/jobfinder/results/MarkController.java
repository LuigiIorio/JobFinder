package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.util.List;
import java.util.Set;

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

        /** @param list the point of the list the visitor was at */
        private String addressAfter(Long postingId, ListAddress list, boolean marked) {
            return switch (this) {
                // Back to the same point of the list: there is one line that says it was marked, or the job again
                case LIST -> marked ? list.withMarked(List.of(postingId)) : list.withJob(postingId);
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
    String mark(@PathVariable Long id, @RequestParam SavedJobStatus status, @RequestParam From from, ListAddress list,
                @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request) {
        return save(List.of(id), status, from.addressAfter(id, list, true), account, request);
    }

    /** @param id the places of a job that the visitor has in front of them */
    @PostMapping("/postings/hide-all")
    String hideAll(@RequestParam List<Long> id, ListAddress list, @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request) {
        return save(id, SavedJobStatus.HIDDEN, list.withMarked(id), account, request);
    }

    private String save(List<Long> ids, SavedJobStatus status, String next, LoggedInAccount account, HttpServletRequest request) {
        List<PostingName> postings = marks.names(ids);
        if (postings.size() < Set.copyOf(ids).size() || ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (account == null) {
            new PendingMark(ids, status, CleanTitle.of(postings.getFirst().title()), next).keep(request);
            return "redirect:/login";
        }
        savedJobs.mark(account.id(), ids, status, Instant.now());
        return "redirect:" + next;
    }

    /**
     * Apply without the script of the page: this answer is in a new tab, so it goes on to the ad. It opens also if the login
     * has ended in the meantime, because nobody needs an account to apply.
     */
    @PostMapping("/postings/{id}/apply")
    ResponseEntity<Void> apply(@PathVariable Long id, @AuthenticationPrincipal LoggedInAccount account) {
        PostingName posting = marks.names(List.of(id)).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (account != null) {
            savedJobs.mark(account.id(), List.of(id), SavedJobStatus.APPLIED, Instant.now());
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).header(HttpHeaders.LOCATION, posting.url()).build();
    }

    @PostMapping("/postings/{id}/unmark")
    String unmark(@PathVariable Long id, @RequestParam From from, ListAddress list, @AuthenticationPrincipal LoggedInAccount account) {
        if (account == null) {
            return "redirect:/login"; // the login ended while the page was open
        }
        savedJobs.unmark(account.id(), id);
        return "redirect:" + from.addressAfter(id, list, false);
    }

    /** Undoes "Hide all": what became an application in the meantime stays. */
    @PostMapping("/postings/show-all")
    String showAll(@RequestParam List<Long> id, ListAddress list, @AuthenticationPrincipal LoggedInAccount account) {
        if (account == null) {
            return "redirect:/login";
        }
        savedJobs.unhide(account.id(), id);
        return "redirect:" + list.withJob(id.getFirst());
    }

    @GetMapping("/my-jobs")
    String myJobs(@AuthenticationPrincipal LoggedInAccount account, Model model) {
        Marks mine = marks.of(account);
        model.addAttribute("applied", mine.with(SavedJobStatus.APPLIED));
        model.addAttribute("hidden", mine.with(SavedJobStatus.HIDDEN));
        return "my-jobs";
    }
}
