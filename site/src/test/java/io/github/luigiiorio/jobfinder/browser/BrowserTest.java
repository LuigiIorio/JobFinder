package io.github.luigiiorio.jobfinder.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import com.sun.net.httpserver.HttpServer;
import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.login.FakeProviders;
import io.github.luigiiorio.jobfinder.login.LoginProviders;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * A real browser that clicks on the site as a visitor does, with made-up jobs. Only the paths that matter: what the server answers is
 * tried by the other tests, which are faster. Every mistake found in the scripts of the pages becomes a test here.
 *
 * <p>There are 30 jobs, "Developer 30" is the newest. By number: every third one is junior, then mid, then senior. The odd ones are in
 * Berlin, the even ones in Paris. Of every five, two are remote, one hybrid, one in the office, and one does not say it. Of every ten, one
 * helps who moves there, one wants who already lives there, and one can be done from anywhere.
 *
 * <p>No fixed waits: every check of Playwright tries again until it is true, or until {@link #PATIENCE} is over.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class BrowserTest {

    private static final int JOBS = 30;
    private static final Duration PATIENCE = Duration.ofSeconds(20);

    private static LocalBrowser local;
    private static HttpServer companies;

    @LocalServerPort
    int port;

    @Autowired
    SiteCopy siteCopy;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    JdbcTemplate jdbc;

    private final List<String> mistakes = new ArrayList<>();
    private BrowserContext visitor;
    private Page page;

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeLogin {

        @Bean
        FakeProviders fakeProviders() {
            return new FakeProviders(0);
        }

        @Bean
        @Primary
        LoginProviders fakeLoginProviders(FakeProviders fakeProviders) {
            return fakeProviders.registrations();
        }
    }

    @BeforeAll
    static void openTheBrowser() throws Exception {
        PlaywrightAssertions.setDefaultAssertionTimeout(PATIENCE.toMillis());
        local = new LocalBrowser();
        companies = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        companies.createContext("/", exchange -> {
            byte[] ad = "<h1>The site of the company</h1>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, ad.length);
            exchange.getResponseBody().write(ad);
            exchange.close();
        });
        companies.start();
    }

    @AfterAll
    static void closeTheBrowser() {
        if (local != null) {
            local.close();
        }
        if (companies != null) {
            companies.stop(0);
        }
    }

    /** Every test is a new visitor: no cookies, nothing chosen. */
    @BeforeEach
    void aNewVisitor() {
        IntStream.rangeClosed(1, JOBS).forEach(id -> {
            MadeUpAd ad = ad(id).arrivesIn(siteCopy);
            siteCopy.receive(ad.read(facts(id), ad.message().publishedAt()));
        });
        visitor = local.browser().newContext();
        visitor.setDefaultTimeout(PATIENCE.toMillis());
        visitor.onWebError(mistake -> mistakes.add(mistake.error()));
        page = visitor.newPage();
        page.navigate(home());
    }

    @AfterEach
    void emptyDatabase() {
        if (visitor != null) {
            visitor.close();
        }
        for (String table : List.of("visit_origin", "visit_filter", "visit_day", "visitor_today", "visit_secret", "account", "problem_report")) {
            jdbc.update("delete from " + table);
        }
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    /** A script that stops can leave a page that still looks right: whatever the test looks at, no script may stop. */
    @AfterEach
    void noScriptStopped() {
        assertThat(mistakes).isEmpty();
    }

    // The first visit

    @Test
    void theExampleClosesWithTheXAndDoesNotComeBack() {
        page.evaluate("() => window.samePage = true");
        assertThat(page.locator(".example")).isVisible();

        page.getByLabel("Close").click();
        assertThat(page.locator(".example")).hasCount(0);
        assertThat(page.locator("summary:has(#places-chosen)")).isFocused(); // the X is gone: the keyboard goes on from the filters
        assertThat(page.evaluate("() => window.samePage")).isEqualTo(true);

        page.reload();
        assertThat(count(page)).hasText("30");
        assertThat(page.locator(".example")).hasCount(0);
    }

    /** From Google. With the first filter it becomes the list of the home page, without the title of the city. */
    @Test
    void theFiltersGoOnFromThePageOfACity() {
        page.navigate(home() + "jobs/berlin");
        assertThat(page.locator("h1")).hasText("Developer jobs in Berlin");
        assertThat(cards(page)).hasText(developers(IntStream.of(29, 23, 19, 13, 9, 3)));

        filter(page, "Junior").check();
        assertThat(cards(page)).hasText(developers(IntStream.of(9, 3)));
        assertThat(page.locator("#places-chosen")).hasText("Berlin");
        assertThat(page.locator("h1")).hasText("Developer jobs");
        assertThat(page).hasURL(Pattern.compile("/\\?where=CITIES&cities=Berlin&levels=JUNIOR"));

        card(page, 3).click();
        assertThatIsOpen(3);
    }

    // The filters

    @Test
    void theListFollowsEveryFilterThatIsChosenAndTakenAway() {
        assertThat(count(page)).hasText("30");

        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");
        assertThat(cards(page)).hasText(developers(IntStream.of(30, 27, 24, 21, 18, 15, 12, 9, 6, 3)));

        filter(page, "Hybrid").check();
        assertThat(cards(page)).hasText(developers(IntStream.of(18, 3)));
        page.reload();
        assertThat(cards(page)).hasText(developers(IntStream.of(18, 3)));

        filter(page, "Junior").uncheck();
        assertThat(cards(page)).hasText(developers(IntStream.of(28, 23, 18, 13, 8, 3)));

        page.getByText("Clear filters").click();
        assertThat(count(page)).hasText("30");
        assertThat(filter(page, "Hybrid")).not().isChecked();
    }

    @Test
    void aCityIsChosenInTheMenu() {
        page.locator("summary:has(#places-chosen)").click();
        page.getByLabel("Some cities").check();
        page.getByLabel("Berlin", new Page.GetByLabelOptions().setExact(true)).check();

        assertThat(page.locator("#places-chosen")).hasText("Berlin");
        assertThat(count(page)).hasText("15");
        assertThat(page.locator("#list .where").first()).containsText("Berlin (Germany)");

        page.keyboard().press("Escape");
        assertThat(page.getByLabel("Some cities")).not().isVisible();
    }

    /** All the made-up ads ask for English. */
    @Test
    void aLanguageIsFoundWithTheSearch() {
        page.locator("summary:has(#languages-chosen)").click();
        page.getByText("More languages").click();
        page.getByLabel("Search a language").fill("pol");
        assertThat(page.locator("#more-languages label:visible")).hasText(new String[] {"Polish"});

        page.getByLabel("Polish").check();
        assertThat(page.locator("#languages")).containsText("Polish"); // it goes up, with the ones always in sight
        assertThat(page.locator("#languages-chosen")).hasText("Polish");
        assertThat(page.locator("#list .empty")).hasText("No jobs with these filters today. Try with fewer.");

        page.getByLabel("English", new Page.GetByLabelOptions().setExact(true)).check();
        assertThat(count(page)).hasText("30");
    }

    /** The answers of the first clicks arrive after the last click: they must not win. */
    @Test
    void manyFastClicksEndWithTheListOfTheLastOne() {
        page.evaluate("""
                () => ['JUNIOR', 'MID', 'SENIOR', 'REMOTE', 'JUNIOR', 'SENIOR']
                    .forEach(value => document.querySelector(`#filters input[value=${value}]`).click())""");

        assertThat(cards(page)).hasText(developers(IntStream.of(22, 16, 7, 1)));
        assertThat(page).hasURL(Pattern.compile("levels=MID&.*workModes=REMOTE"));
    }

    /** An open menu covers the first jobs of the list: who goes on with Tab would not see where they are. */
    @Test
    void aMenuClosesWhenTabGoesOutOfIt() {
        Locator endOfTheMenu = page.getByText("More languages");
        page.locator("summary:has(#languages-chosen)").focus();
        page.keyboard().press("Enter");
        endOfTheMenu.focus();
        assertThat(endOfTheMenu).isVisible();

        page.keyboard().press("Tab");
        assertThat(filter(page, "Remote")).isFocused();
        assertThat(endOfTheMenu).not().isVisible();
    }

    @Test
    void theJobsThatDoNotSayItAreShownAtTheEnd() {
        filter(page, "Remote").check();
        assertThat(count(page)).hasText("12");

        page.getByText("Show them").click();
        assertThat(page.locator("#not-said")).hasText("These jobs don't say the work mode");
        assertThat(cards(page)).hasText(developers(IntStream.of(27, 26, 22, 21, 17, 16, 12, 11, 7, 6, 2, 1, 30, 25, 20, 15, 10, 5)));
    }

    @Test
    void relocationWelcomeIsAButtonAndALabel() {
        assertThat(card(page, 30).locator("xpath=ancestor::article")).not().containsText("Relocation");
        assertThat(page.locator("#list .moving")).hasText(new String[]{"Relocation welcome", "Relocation welcome"});
        assertThat(page.locator("#list .residents")).hasText(new String[]{"Must already live there", "Must already live there"});
        assertThat(filter(page, "Relocation welcome")).not().isChecked();

        assertThat(page.getByText("Only jobs that say it")).isVisible();
        filter(page, "Relocation welcome").check();
        assertThat(cards(page)).hasText(developers(IntStream.of(21, 11, 1)));
        assertThat(page.locator("#list .moving")).hasCount(3);
        assertThat(page.locator("#open .facts .moving")).hasText("Relocation welcome");
        assertThat(page.locator("#open .facts div:has(.moving) q")).hasText("We help you to move here");

        Page nextVisit = visitor.newPage();
        nextVisit.navigate(home());
        assertThat(filter(nextVisit, "Relocation welcome")).isChecked();
        filter(page, "Relocation welcome").uncheck();
        assertThat(count(page)).hasText("30");
    }

    /** From the page with its own address, the next clicks stay among the same jobs. */
    @Test
    void thePageOfTheRelocationHasTheButtonOn() {
        page.navigate(home() + "jobs/relocation");
        assertThat(filter(page, "Relocation welcome")).isChecked();
        assertThat(cards(page)).hasText(developers(IntStream.of(21, 11, 1)));

        filter(page, "Hybrid").check();
        assertThat(count(page)).hasText("0");
        filter(page, "Hybrid").uncheck();
        assertThat(cards(page)).hasText(developers(IntStream.of(21, 11, 1)));
    }

    @Test
    void theLastDaysKeepTheFilters() {
        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");

        page.getByText("Last 7 days").click();
        assertThat(cards(page)).hasText(developers(IntStream.of(30, 27, 24, 21)));
        filter(page, "Junior").uncheck();
        assertThat(cards(page)).hasText(developers(IntStream.iterate(30, id -> id >= 21, id -> id - 1)));
        assertThat(filter(page, "Junior")).not().isChecked();
    }

    /** seen.js counts them. A browser guided by a program is not counted, so this one says that it is not. */
    @Test
    void whatAVisitorLooksForIsCounted() {
        try (BrowserContext person = local.browser().newContext(new Browser.NewContextOptions()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0"))) {
            person.setDefaultTimeout(PATIENCE.toMillis());
            person.addInitScript("Object.defineProperty(Navigator.prototype, 'webdriver', {get: () => false})");
            Page list = person.newPage();
            list.navigate(home());

            filter(list, "Junior").check();
            assertThat(count(list)).hasText("10");
            list.locator("summary:has(#places-chosen)").click();
            list.getByLabel("Some cities").check(); // no city yet: it is still the same search
            assertThat(list).hasURL(Pattern.compile("where=CITIES"));
            list.locator("summary:has(#languages-chosen)").click();
            filter(list, "Italian").check();
            assertThat(list.locator("#list .empty")).hasText("No jobs with these filters today. Try with fewer.");
            filter(list, "Italian").uncheck();
            assertThat(count(list)).hasText("10");
            list.getByText("Last 24 hours").click(); // an empty list here only says that nothing is new
            assertThat(list.locator("#period [aria-current]")).hasText("Last 24 hours");
            list.locator("summary:has(#languages-chosen)").click();
            filter(list, "Italian").check();
            assertThat(list.locator("#list .empty")).isVisible();

            await().untilAsserted(() -> {
                assertThat(jdbc.queryForMap("select searches, searches_without_jobs from visit_day"))
                        .isEqualTo(Map.of("searches", 4, "searches_without_jobs", 1));
                assertThat(jdbc.queryForList("select kind || ' ' || value || ' ' || chosen || ' ' || without_jobs from visit_filter", String.class))
                        .containsExactlyInAnyOrder("levels JUNIOR 1 1", "languages Italian 2 1");
            });
        }
    }

    /** The filters are saved for the next visit, the period is not: nobody must miss the older jobs without knowing why. */
    @Test
    void everyVisitStartsFromAllTheDays() {
        assertThat(page.locator("#period a")).hasText(new String[]{"All", "Last 7 days", "Last 24 hours"});
        assertThat(chosenPeriod(page)).hasText("All");

        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");
        page.getByText("Last 24 hours").click();
        assertThat(chosenPeriod(page)).hasText("Last 24 hours");
        assertThat(cards(page)).hasText(developers(IntStream.of(30)));
        page.reload();
        assertThat(chosenPeriod(page)).hasText("Last 24 hours");

        Page nextVisit = visitor.newPage();
        nextVisit.navigate(home());
        assertThat(filter(nextVisit, "Junior")).isChecked();
        assertThat(chosenPeriod(nextVisit)).hasText("All");
        assertThat(count(nextVisit)).hasText("10");
    }

    /** On a slow connection the period waits for the new list, and must still be the one that was clicked. */
    @Test
    void aPeriodClickedWhileTheListChangesIsTheOneThatOpens() {
        List<Route> onItsWay = new ArrayList<>();
        page.route("**/filters", onItsWay::add);
        filter(page, "Junior").check();
        page.getByText("Last 7 days").click();
        onItsWay.forEach(Route::resume);

        assertThat(chosenPeriod(page)).hasText("Last 7 days");
        assertThat(cards(page)).hasText(developers(IntStream.of(30, 27, 24, 21)));
    }

    /** Also after "reload": the saved filters are the last ones chosen in any tab. */
    @Test
    void twoTabsHaveDifferentFilters() {
        Page other = visitor.newPage();
        other.navigate(home());
        filter(page, "Junior").check();
        assertThat(page).hasURL(Pattern.compile("levels=JUNIOR"));
        filter(other, "Senior").check();
        assertThat(cards(other).first()).hasText("Developer 29");

        page.reload();
        assertThat(filter(page, "Junior")).isChecked();
        assertThat(filter(page, "Senior")).not().isChecked();
        filter(page, "Hybrid").check();
        assertThat(cards(page)).hasText(developers(IntStream.of(18, 3)));

        other.reload();
        assertThat(cards(other).first()).hasText("Developer 29");
        assertThat(filter(other, "Hybrid")).not().isChecked();
    }

    // The list and the ads

    @Test
    void anAdOpensNextToTheListWithoutLoadingThePageAgain() {
        page.evaluate("() => window.samePage = true");

        card(page, 27).click();
        assertThatIsOpen(27);
        assertThat(page).hasTitle("Developer 27 - JobFinder");
        assertThat(page.locator("#list [aria-current=true]")).hasText("Developer 27");
        assertThat(page.evaluate("() => window.samePage")).isEqualTo(true);

        page.reload(); // the address is the one to send to somebody
        assertThatIsOpen(27);
    }

    @Test
    void theArrowsGoThroughTheListAndEscGoesBackToIt() {
        card(page, 30).focus();
        page.keyboard().press("ArrowDown");
        page.keyboard().press("ArrowDown");
        page.keyboard().press("ArrowUp");
        page.keyboard().press("ArrowDown");
        assertThat(card(page, 28)).isFocused();

        page.keyboard().press("Enter");
        assertThatIsOpen(28);
        assertThat(page.locator("#open h2")).isFocused(); // who listens to the page hears the ad

        page.keyboard().press("Escape");
        assertThat(card(page, 28)).isFocused();
    }

    @Test
    void aPartOfTheAdStaysClosedInEveryAd() {
        page.locator("#open").getByText("Summary", new Locator.GetByTextOptions().setExact(true)).click();
        assertThat(page.locator("#open .facts")).not().isVisible();

        card(page, 28).click();
        assertThatIsOpen(28);
        assertThat(page.locator("#open .facts")).not().isVisible();
        assertThat(page.locator("#open .text")).isVisible();
        page.reload();
        assertThatIsOpen(28);
        assertThat(page.locator("#open .facts")).not().isVisible();
    }

    /** There is no room for two columns: a card, or a link received from somebody, opens the page of the ad. */
    @Test
    void onANarrowScreenAnAdHasThePageForItself() {
        page.setViewportSize(390, 844);
        card(page, 28).click();
        assertThat(page).hasURL(home() + "postings/28");
        assertThat(page.locator("h1")).hasText("Developer 28");

        page.goBack();
        assertThat(cards(page)).hasCount(25);
        page.navigate(home() + "?job=27");
        assertThat(page).hasURL(home() + "postings/27");
        assertThat(page.locator("h1")).hasText("Developer 27");
    }

    /** Who comes from a link to one ad finds the others. */
    @Test
    void thePageOfAnAdLeadsToAllTheJobs() {
        page.navigate(home() + "postings/24");
        page.getByText("See all the developer jobs in Europe").click();
        assertThat(page).hasURL(home());
        assertThat(count(page)).hasText("30");
    }

    /** On a slow connection: the ad was asked before the filter, and arrives after the new list. */
    @Test
    void aSlowAdDoesNotOpenOverTheListOfANewFilter() {
        List<Route> onItsWay = new ArrayList<>();
        page.route("**/panel*", onItsWay::add);
        card(page, 28).click();
        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");
        onItsWay.forEach(Route::resume);

        assertThat(page.locator("#open")).hasJSProperty("inert", false); // nothing is arriving any more
        assertThatIsOpen(30);
        assertThat(page).hasTitle("JobFinder - Developer jobs in Europe");
    }

    @Test
    void backAndForwardGoThroughTheAds() {
        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");
        card(page, 24).click();
        assertThatIsOpen(24);
        card(page, 15).click();
        assertThatIsOpen(15);

        page.goBack();
        assertThatIsOpen(24);
        page.goBack();
        assertThatIsOpen(30);
        page.goForward();
        assertThatIsOpen(24);
        page.goForward();
        assertThatIsOpen(15);
        assertThat(count(page)).hasText("10");
    }

    /** The first ad opens on its own: the tab must have the title of the list, as when the page was opened. */
    @Test
    void backToTheListGivesItsTitleBackToTheTab() {
        assertThat(page).hasTitle("JobFinder - Developer jobs in Europe");
        card(page, 28).click();
        assertThat(page).hasTitle("Developer 28 - JobFinder");

        page.goBack();
        assertThatIsOpen(30);
        assertThat(page).hasURL(home());
        assertThat(page).hasTitle("JobFinder - Developer jobs in Europe");

        page.goForward();
        assertThat(page).hasTitle("Developer 28 - JobFinder");
        page.reload(); // now the page starts with the title of the ad
        page.goBack();
        assertThatIsOpen(30);
        assertThat(page).hasTitle("JobFinder - Developer jobs in Europe");
    }

    /** The page was loaded again, and the list was at the top: who was at the last job had to look for the place again. */
    @Test
    void backToAListWithAnAddressOfItsOwnKeepsThePlaceInIt() {
        page.navigate(home() + "jobs/junior");
        card(page, 3).click();
        assertThatIsOpen(3);
        Object place = page.evaluate("() => document.getElementById('list').scrollTop");
        assertThat(((Number) place).doubleValue()).isPositive();

        page.goBack();
        assertThat(page).hasURL(home() + "jobs/junior");
        assertThatIsOpen(30);
        assertThat(page).hasTitle("Junior developer jobs in Europe for English speakers - JobFinder");
        assertThat(page.evaluate("() => document.getElementById('list').scrollTop")).isEqualTo(place);
    }

    /** With other filters chosen in between, or after "reload", the page of the city is not there any more: it is loaded again. */
    @Test
    void backToThePageOfACityBringsItsListBack() {
        page.navigate(home() + "jobs/berlin");
        card(page, 3).click();
        assertThatIsOpen(3);
        filter(page, "Junior").check();
        assertThat(count(page)).hasText("2");
        page.goBack();
        assertThat(count(page)).hasText("6");
        assertThat(page.locator("h1")).hasText("Developer jobs in Berlin");

        card(page, 3).click();
        assertThatIsOpen(3);
        page.reload();
        assertThatIsOpen(3);
        page.goBack();
        assertThat(page.locator("h1")).hasText("Developer jobs in Berlin");
        assertThat(count(page)).hasText("6");
    }

    @Test
    void theOtherJobsAreOnTheNextPage() {
        assertThat(cards(page)).hasText(developers(IntStream.iterate(30, id -> id >= 6, id -> id - 1)));

        page.getByLabel("Next page").click();
        assertThat(cards(page)).hasText(developers(IntStream.of(5, 4, 3, 2, 1)));
        card(page, 2).click();
        assertThatIsOpen(2);
        page.reload();
        assertThatIsOpen(2);
        assertThat(cards(page)).hasCount(5);

        page.getByLabel("Previous page").click();
        assertThat(cards(page)).hasCount(25);
    }

    /** Some companies write a notice as if it were code: its line does not break on its own. */
    @Test
    void aLongLineInAnAdDoesNotMakeThePageWider() {
        String notice = "We will only contact you from our own email address. ".repeat(10);
        MadeUpAd ad = ad(28).withText("<p>The job</p><pre><code>" + notice + "</code></pre>").arrivesIn(siteCopy);
        siteCopy.receive(ad.read(facts(28), ad.message().publishedAt()));

        page.navigate(home() + "postings/28");
        assertThat(page.locator(".text pre")).isVisible();
        assertThat(page.evaluate("() => document.documentElement.scrollWidth - innerWidth")).isEqualTo(0);
    }

    @Test
    void theBoxOfHideClosesWithEsc() {
        card(page, 28).click();
        assertThatIsOpen(28);
        Locator hide = page.locator("#open .needs-login summary");
        hide.focus();
        page.keyboard().press("Enter");
        page.keyboard().press("Tab");
        assertThat(page.getByText("Log in and hide it")).isFocused();

        page.keyboard().press("Escape");
        assertThat(page.getByText("Log in and hide it")).not().isVisible();
        assertThat(hide).isFocused();
        page.keyboard().press("Escape");
        assertThat(card(page, 28)).isFocused();
    }

    // Apply

    @Test
    void applyOpensTheAdInANewTabAndTheListStays() {
        card(page, 28).click();
        assertThatIsOpen(28);

        Page ad = visitor.waitForPage(() -> apply().click());
        assertThat(ad).hasURL(companySite(28));
        assertThat(ad.locator("h1")).hasText("The site of the company");
        assertThatIsOpen(28);
        assertThat(cards(page)).hasCount(25);
    }

    @Test
    void aJobInManyPlacesAsksWhereToApply() {
        for (int id : new int[] {29, 28}) { // Berlin and Paris
            MadeUpAd ad = MadeUpAd.of(id, "Developer in two places", ad(id).message().publishedAt()).at(companySite(id)).arrivesIn(siteCopy);
            siteCopy.receive(ad.read(facts(id), ad.message().publishedAt()));
        }
        page.reload();
        assertThat(count(page)).hasText("29");
        card(page, 29).click();
        assertThat(page.locator("#open h2")).hasText("Developer in two places");
        assertThat(apply().first()).not().isVisible();

        page.getByText("Apply: choose one of 2 places").click();
        Locator paris = page.locator("#open .places li").filter(new Locator.FilterOptions().setHasText("Paris (France)"));
        Page ad = visitor.waitForPage(() -> paris.getByText("Apply").click());
        assertThat(ad).hasURL(companySite(28));
    }

    /** Between two checks of the ads: the visitor has the job in front of them, and it is not there any more. */
    @Test
    void applyOnAJobThatHasJustClosedSaysIt() {
        card(page, 28).click();
        assertThatIsOpen(28);
        ad(28).closed(Instant.now()).arrivesIn(siteCopy);

        Page answer = visitor.waitForPage(() -> apply().click());
        assertThat(answer.locator("h1")).hasText("This job is closed");

        page.reload(); // the address still names it: the ad is there to read, but not in the list
        assertThat(page.locator("#open .warning")).hasText("This job is no longer on the company site.");
        assertThat(apply()).hasCount(0);
        assertThat(card(page, 28)).hasCount(0);
        assertThat(count(page)).hasText("29");
    }

    @Test
    void withALoginApplyAlsoMarksTheJob() {
        logIn();
        card(page, 28).click();
        assertThatIsOpen(28);

        Page ad = visitor.waitForPage(() -> apply().click());
        assertThat(ad).hasURL(companySite(28));
        assertThat(page.locator("#list .just-marked")).containsText("Developer 28");
        assertThat(count(page)).hasText("29");

        moveTheMouse(); // apply.js ignores a click on a new page until the mouse has moved
        page.locator("#list .just-marked").getByText("Undo").click();
        assertThat(card(page, 28)).isVisible();
        assertThat(count(page)).hasText("30");
    }

    // Hide, and the account

    /** Who comes from a link to an ad, or from Google to a city, does not look for it again after the login. */
    @Test
    void theLoginGoesBackToTheAdOrToTheCity() {
        page.navigate(home() + "postings/24");
        logIn();
        assertThat(page).hasURL(home() + "postings/24");
        page.getByText("Account").click();
        page.getByText("Log out").click();

        page.navigate(home() + "jobs/berlin");
        logIn();
        assertThat(page).hasURL(home() + "jobs/berlin");
        assertThat(page.locator("h1")).hasText("Developer jobs in Berlin");
    }

    /** The visitor comes back to the list as it was, and the job is already hidden. "My jobs" can bring it back. */
    @Test
    void whoHidesAJobWithoutALoginFindsItHiddenAfterIt() {
        filter(page, "Junior").check();
        assertThat(count(page)).hasText("10");
        card(page, 24).click();
        assertThatIsOpen(24);
        page.locator("#open").getByText("Hide", new Locator.GetByTextOptions().setExact(true)).click();
        page.getByText("Log in and hide it").click();
        assertThat(page.locator("main")).containsText("After the login, Developer 24 is marked as hidden");

        page.getByText("Continue with Google").click();
        page.getByText("Anna Test").click();
        assertThat(page.locator("#list .just-marked")).containsText("Developer 24");
        assertThat(count(page)).hasText("9");
        assertThat(filter(page, "Junior")).isChecked();

        page.getByText("My jobs").click();
        assertThat(page.locator("#hidden li")).hasCount(1);
        moveTheMouse();
        page.locator("#hidden li").getByText("Undo").click();
        assertThat(page.locator("#hidden li")).hasCount(0);
        page.locator(".logo").click();
        assertThat(count(page)).hasText("10");
        assertThat(card(page, 24)).isVisible();
    }

    /** With a double click, as many people do: a second request would answer that nobody is logged in. */
    @Test
    void theAccountIsDeletedWithEverythingInIt() {
        logIn();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Account")).click();
        assertThat(page.locator("main")).containsText("anna@example.com");
        page.locator("summary").click();
        doubleClick(page.getByText("Yes, delete everything"), "**/account/delete");

        assertThat(page.locator(".done")).hasText("Your account is deleted, with everything you saved.");
        assertThat(page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Log in"))).isVisible();
        assertThat(jdbc.queryForObject("select count(*) from account", Integer.class)).isZero();
    }

    // Feedback

    @Test
    void aMessageAboutAnAdIsSentOnceAndSaysWhichAd() {
        card(page, 28).click();
        assertThatIsOpen(28);
        page.locator("#open").getByText("Something wrong? Tell me").click();
        page.getByLabel("What happened, or what would you like?").fill("The level is wrong");
        doubleClick(page.getByText("Send", new Page.GetByTextOptions().setExact(true)), "**/feedback");

        assertThat(page.locator(".done")).hasText("Thank you, this really helps. I read every message.");
        assertThat(jdbc.queryForList("select page from problem_report", String.class)).containsExactly("/postings/28");
    }

    // Light and dark

    @Test
    void lightOrDarkIsRememberedInEveryPageAndTab() {
        Page other = visitor.newPage();
        other.navigate(home());
        String light = background(page);

        page.locator("#theme").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        assertThat(background(page)).isNotEqualTo(light);
        assertThat(other.locator("html")).hasAttribute("data-theme", "dark");

        page.getByText("How it works").click();
        assertThat(page).hasURL(Pattern.compile("/how-jobfinder-works$"));
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        page.locator("#theme").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "light");
        assertThat(background(page)).isEqualTo(light);
    }

    // What there is in the page

    private static Locator filter(Page page, String name) {
        return page.locator("#filters").getByLabel(name, new Locator.GetByLabelOptions().setExact(true));
    }

    private static Locator chosenPeriod(Page page) {
        return page.locator("#period a[aria-current]");
    }

    private static Locator count(Page page) {
        return page.locator("#count strong");
    }

    private static Locator cards(Page page) {
        return page.locator("#list .card h2 a");
    }

    private static Locator card(Page page, int id) {
        return page.locator("#list a[data-job='" + id + "']");
    }

    private Locator apply() {
        return page.locator("#open").getByText("Apply", new Locator.GetByTextOptions().setExact(true));
    }

    private void assertThatIsOpen(int id) {
        assertThat(page.locator("#open h2")).hasText("Developer " + id);
        assertThat(card(page, id)).hasAttribute("aria-current", "true");
    }

    private void logIn() {
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Log in")).click();
        page.getByText("Continue with GitHub").click();
        page.getByText("Anna Test").click();
        assertThat(page.getByText("My jobs")).isVisible();
    }

    /** The second click arrives while the first request is on its way. If it sent another one the first would never get its answer. */
    private void doubleClick(Locator button, String address) {
        List<Route> onItsWay = new ArrayList<>();
        page.route(address, onItsWay::add);
        page.waitForConsoleMessage(() -> button.evaluate("""
                button => {
                    button.click();
                    setTimeout(() => { button.click(); console.log('clicked twice'); }, 100);
                }"""));
        page.waitForCondition(() -> !onItsWay.isEmpty());
        onItsWay.getFirst().resume();
    }

    private void moveTheMouse() {
        page.waitForLoadState(); // before it the scripts may not be there to see the mouse
        page.mouse().move(200, 200);
        page.mouse().move(210, 210);
    }

    private static String background(Page page) {
        return (String) page.evaluate("() => getComputedStyle(document.body).backgroundColor");
    }

    private String home() {
        return "http://localhost:" + port + "/";
    }

    private static String companySite(int id) {
        return "http://localhost:" + companies.getAddress().getPort() + "/jobs/" + id;
    }

    // A script that breaks

    /** Two visitors with the same problem are one email. They are not the visitor of the other tests, whose scripts never stop. */
    @Test
    void whenAScriptBreaksIKnowIt(CapturedOutput output) {
        for (int time = 0; time < 2; time++) {
            try (BrowserContext unlucky = local.browser().newContext()) {
                unlucky.setDefaultTimeout(PATIENCE.toMillis());
                Page broken = unlucky.newPage();
                broken.route("**/jobs.js*", route -> {
                    String script = route.fetch().text().replace("choose(id);", "notThere.click();");
                    route.fulfill(new Route.FulfillOptions().setContentType("text/javascript").setBody(script));
                });
                broken.navigate(home());
                broken.waitForResponse("**/script-error", () -> broken.locator("a[data-job]").nth(1).click());
            }
        }

        assertThat(output.toString().lines().filter(line -> line.contains("A script broke"))).singleElement().asString()
                .contains(" ERROR ", "/jobs.js line ", "page /: ", "notThere is not defined");
    }

    /** The style, which the connection of the visitor lost, is not a mistake of the site. */
    @Test
    void whenTheSiteDoesNotGiveAScriptIKnowIt(CapturedOutput output) {
        page.route("**/jobfinder.css*", Route::abort);
        page.route("**/filters.js*", route -> route.fulfill(new Route.FulfillOptions().setStatus(500)));
        page.waitForResponse("**/script-error", () -> page.navigate(home()));

        assertThat(output).containsPattern(" ERROR .*A script broke in a browser: /filters.js line 0, page /: The answer is 500")
                .doesNotContain("A script broke in a browser: /jobfinder.css");
    }

    // The made-up jobs

    private static String[] developers(IntStream ids) {
        return ids.mapToObj(id -> "Developer " + id).toArray(String[]::new);
    }

    /** Three from the last hours, seven from the last days, the others older. */
    private static MadeUpAd ad(int id) {
        int hoursAgo = id >= 28 ? 31 - id : id >= 21 ? 30 + 20 * (27 - id) : 24 * (40 - id);
        return MadeUpAd.of(id, "Developer " + id, Instant.now().minus(Duration.ofHours(hoursAgo))).at(companySite(id));
    }

    private static Facts facts(int id) {
        Seniority level = List.of(Seniority.JUNIOR, Seniority.MID, Seniority.SENIOR).get(id % 3);
        WorkMode workMode = switch (id % 5) {
            case 1, 2 -> WorkMode.REMOTE;
            case 3 -> WorkMode.HYBRID;
            case 4 -> WorkMode.ONSITE;
            default -> null;
        };
        boolean berlin = id % 2 == 1;
        Boolean onlyResidents = switch (id % 10) {
            case 1, 3 -> false;
            case 2 -> true;
            default -> null;
        };
        String sentence = id % 10 == 1 ? "We help you to move here" : id % 10 == 2 ? "You must already live in France" : "Work from anywhere";
        return new Facts(true, List.of(berlin ? "DE" : "FR"), List.of(berlin ? "Berlin" : "Paris"), null, level, List.of("English"), onlyResidents, workMode,
                null, List.of("Java"), onlyResidents == null ? Map.of() : Map.of(Fact.RESIDENCE, new Origin(Origin.Source.STATED, sentence)));
    }
}
