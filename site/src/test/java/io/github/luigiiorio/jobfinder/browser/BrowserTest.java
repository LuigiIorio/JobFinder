package io.github.luigiiorio.jobfinder.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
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
        page = visitor.newPage();
        page.navigate(home());
    }

    @AfterEach
    void emptyDatabase() {
        if (visitor != null) {
            visitor.close();
        }
        jdbc.update("delete from account");
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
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
        Locator lastLanguage = page.locator("#languages input").last();
        page.locator("summary:has(#languages-chosen)").focus();
        page.keyboard().press("Enter");
        lastLanguage.focus();
        assertThat(lastLanguage).isVisible();

        page.keyboard().press("Tab");
        assertThat(filter(page, "Remote")).isFocused();
        assertThat(lastLanguage).not().isVisible();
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
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Log in")).click();
        page.getByText("Continue with GitHub").click();
        page.getByText("Anna Test").click();
        assertThat(page.getByText("My jobs")).isVisible();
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

    private void moveTheMouse() {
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
