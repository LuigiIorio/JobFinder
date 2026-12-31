package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.city.CityFinder;
import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.filter.VisitorFilters;
import io.swagger.v3.oas.annotations.Hidden;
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
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/** The home page, with the list on the left and an ad on the right, the same list with an address for each city, and the page of one ad. */
@Controller
class ResultsController {

    /** Longer than every name of a city with its region and country. */
    private static final int LONGEST_CITY = 100;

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
        // An address with filters is not a first look: it comes from a link, or from a list with an address of its own
        model.addAttribute("welcome", WelcomeController.isWelcome(account, request) && !filters.inUse());
        model.addAttribute("job", job);
        model.addAttribute("expired", expired != null);
        return "results";
    }

    /** The filters are the ones of the page, whatever the visitor saved. The saved ones do not change until the visitor chooses. */
    @GetMapping("/jobs/{address}")
    String list(@PathVariable String address, @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        ListPage listPage = ListPage.at(address).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Instant now = Instant.now();
        Marks marked = marks.of(account);
        model.addAttribute("listPage", listPage);
        ResultsPage page = resultsService.page(now, listOf(listPage.filters()), listPage.filters(), marked, null, List.of());
        model.addAttribute("page", page);
        model.addAttribute("fewJobs", page.shown() < ListPage.FEW_JOBS);
        if (listPage.remote() != null) {
            model.addAttribute("remote", listOf(listPage.remote()));
            model.addAttribute("remoteJobs", resultsService.count(now, listPage.remote(), marked));
        }
        model.addAttribute("choices", FilterChoices.all());
        model.addAttribute("welcome", WelcomeController.isWelcome(account, request));
        return "results";
    }

    /** All the lists with an address of their own, and how many jobs each one has. */
    @GetMapping("/jobs")
    String lists(Model model) {
        model.addAttribute("jobs", resultsService.jobsOfTheListPages());
        model.addAttribute("cities", ListPage.CITIES);
        model.addAttribute("others", ListPage.OTHERS);
        return "job-lists";
    }

    /** For the search of the filters (filters.js), that asks for them when it opens: most visitors never do. */
    @GetMapping("/cities")
    @ResponseBody
    @Hidden
    List<OpenCity> cities() {
        return resultsService.openCities();
    }

    /** For the same search, when no city with open jobs has this name: if the name is right, there is nothing to correct in it. */
    @GetMapping("/cities/known")
    @ResponseBody
    @Hidden
    boolean isKnown(@RequestParam String name) {
        return name.length() <= LONGEST_CITY && CityFinder.isAnEnglishName(name);
    }

    private static ListAddress listOf(FilterSettings filters) {
        return new ListAddress(null, null, null, filters);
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
