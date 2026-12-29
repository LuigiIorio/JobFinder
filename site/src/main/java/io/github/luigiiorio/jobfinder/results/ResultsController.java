package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.VisitorFilters;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** The home page, with the list on the left and an ad on the right, the same list for one city, and the page of one ad. */
@Controller
class ResultsController {

    private final ResultsService resultsService;
    private final VisitorFilters visitorFilters;
    private final MarksService marks;

    ResultsController(ResultsService resultsService, VisitorFilters visitorFilters, MarksService marks) {
        this.resultsService = resultsService;
        this.visitorFilters = visitorFilters;
        this.marks = marks;
    }

    /** The parts of the ad that the visitor closed: "summary", "text". The browser writes them (ad.js). */
    @ModelAttribute("closedParts")
    Set<String> closedParts(@CookieValue(name = "closed-parts", defaultValue = "") String closed) {
        return new HashSet<>(Arrays.asList(closed.split("\\.")));
    }

    /**
     * @param list    the point of the list to show
     * @param asked   the filters of this tab, if the address has them
     * @param job     the ad open next to the list, null for the first one
     * @param marked  the jobs marked with the last click
     * @param expired there if what was just sent was refused, because the page was too old
     * @param account null without a login
     */
    @GetMapping("/")
    String results(ListAddress list, FilterSettings asked, @RequestParam(required = false) Long job, @RequestParam(defaultValue = "") List<Long> marked,
                   @RequestParam(required = false) String expired,
                   @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        FilterSettings filters = visitorFilters.of(account, request, asked);
        ResultsPage page = resultsService.page(Instant.now(), list.with(filters), filters, marks.of(account), job, marked);
        model.addAttribute("page", page);
        model.addAttribute("missing", job != null && (page.open() == null || !page.open().card().id().equals(job)));
        model.addAttribute("choices", FilterChoices.all());
        model.addAttribute("welcome", WelcomeController.isWelcome(account, request));
        model.addAttribute("job", job);
        model.addAttribute("expired", expired != null);
        return "results";
    }

    /** The filters are the ones of the city, whatever the visitor saved. The saved ones do not change until the visitor chooses. */
    @GetMapping("/jobs/{address}")
    String city(@PathVariable String address, @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        CityPage city = CityPage.at(address).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Instant now = Instant.now();
        Marks marked = marks.of(account);
        ListAddress remote = new ListAddress(null, null, null, city.remote());
        model.addAttribute("city", city);
        model.addAttribute("page", resultsService.page(now, new ListAddress(null, null, null, city.there()), city.there(), marked, null, List.of()));
        model.addAttribute("remote", remote);
        model.addAttribute("remoteJobs", resultsService.count(now, remote, marked));
        model.addAttribute("choices", FilterChoices.all());
        model.addAttribute("welcome", WelcomeController.isWelcome(account, request));
        return "results";
    }

    /** Only the ad, to open it next to the list without loading the page again (jobs.js). The parameters are the ones of the list. */
    @GetMapping("/postings/{id}/panel")
    String panel(@PathVariable Long id, ListAddress list, FilterSettings asked,
                 @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        FilterSettings filters = visitorFilters.of(account, request, asked);
        model.addAttribute("ad", resultsService.ad(id, Instant.now(), list, filters, marks.of(account))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("list", list.with(filters));
        return "ad :: panel";
    }

    @GetMapping("/postings/{id}")
    String posting(@PathVariable Long id, @AuthenticationPrincipal LoggedInAccount account, Model model) {
        model.addAttribute("ad", resultsService.ad(id, Instant.now(), marks.of(account))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "posting";
    }
}
