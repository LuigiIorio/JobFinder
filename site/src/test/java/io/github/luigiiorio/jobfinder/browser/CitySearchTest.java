package io.github.luigiiorio.jobfinder.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The search of a city in the filters (cities.js), in a real browser. Like BrowserTest: no fixed waits, and no script may stop.
 *
 * <p>Every job is in an office, for a junior who speaks English. Berlin has three, Augsburg two, each other city one.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class CitySearchTest {

    private static final Duration PATIENCE = Duration.ofSeconds(20);
    private static final String AUGSBURG = "2954172";
    /** Nobody looks for a developer there in these tests. */
    private static final String BERGAMO = "3182164";
    private static final String[][] PLACES = {{"DE", "Berlin"}, {"DE", "Berlin"}, {"DE", "Berlin"}, {"DE", "Augsburg"}, {"DE", "Augsburg"},
            {"DE", "Halle, Saxony-Anhalt"}, {"DE", "Halle, North Rhine-Westphalia"}, {"DE", "Düsseldorf"}, {"RO", "Cluj-Napoca"},
            {"ES", "Málaga"}, {"PL", "Łódź"}, {"IT", "Milano"}, {"DE", "Mainz"}, {"IT", "Naples"}};

    private static LocalBrowser local;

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

    @BeforeAll
    static void openTheBrowser() throws Exception {
        PlaywrightAssertions.setDefaultAssertionTimeout(PATIENCE.toMillis());
        local = new LocalBrowser();
    }

    @AfterAll
    static void closeTheBrowser() {
        if (local != null) {
            local.close();
        }
    }

    @BeforeEach
    void aNewVisitor() {
        for (int id = 1; id <= PLACES.length; id++) {
            String[] place = PLACES[id - 1];
            MadeUpAd ad = MadeUpAd.of(id, "Developer " + id, Instant.now().minus(Duration.ofHours(id))).arrivesIn(siteCopy);
            siteCopy.receive(ad.read(new Facts(true, List.of(place[0]), List.of(place[1]), null, Seniority.JUNIOR, List.of("English"), null,
                    WorkMode.ONSITE, null, List.of("Java"), Map.of()), ad.message().publishedAt()));
        }
        visitor = newVisitor(new Browser.NewContextOptions());
        page = visitor.newPage();
        page.navigate(home());
    }

    @AfterEach
    void emptyDatabase() {
        visitor.close();
        for (String table : List.of("visit_origin", "visit_filter", "visit_day", "visitor_today", "visit_secret")) {
            jdbc.update("delete from " + table);
        }
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @AfterEach
    void noScriptStopped() {
        assertThat(mistakes).isEmpty();
    }

    // The search

    /** In the address it is a number. The browser of the other tests is not counted, because a program guides it: this one says that it is a person. */
    @Test
    void aChosenCityIsCountedWithItsName() {
        visitor.close();
        visitor = newVisitor(new Browser.NewContextOptions()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0"));
        visitor.addInitScript("Object.defineProperty(Navigator.prototype, 'webdriver', {get: () => false})");
        page = visitor.newPage();
        page.navigate(home());
        openTheMenu();
        choose("augsb");
        assertThat(count()).hasText("2");
        choose("berlin");
        assertThat(count()).hasText("5");

        await().untilAsserted(() -> assertThat(jdbc.queryForList("select kind || ' ' || value || ' ' || chosen || ' ' || without_jobs from visit_filter", String.class))
                .containsExactlyInAnyOrder("cities Augsburg, Germany 1 0", "cities Berlin, Germany 1 0"));
    }

    @Test
    void aCityIsFoundWhileItIsWrittenAndChosenWithEnter() {
        page.evaluate("() => window.samePage = true");
        openTheMenu();
        field().pressSequentially("augsb");
        assertThat(found()).hasText(new String[] {"Augsburg, Germany"});
        assertThat(field()).hasAttribute("aria-expanded", "true");
        assertThat(said()).hasText("1 city");
        field().press("Enter");

        assertThat(chips()).hasText(new String[] {"Augsburg, Germany"});
        assertThat(page.getByLabel("Some cities")).isChecked();
        assertThat(said()).hasText("Augsburg, Germany added");
        assertThat(page.locator("#places-chosen")).hasText("Augsburg");
        assertThat(count()).hasText("2");
        assertThat(page).hasURL(Pattern.compile("where=CITIES&cities=" + AUGSBURG + "$"));

        // Ready for the next one, on the same page
        assertThat(field()).isFocused();
        assertThat(field()).hasValue("");
        assertThat(found()).hasCount(0);
        assertThat(page.evaluate("() => window.samePage")).isEqualTo(true);
    }

    @Test
    void accentsAndCapitalLettersDoNotCount() {
        openTheMenu();
        Map.of("malaga", "Malaga, Spain", "MÁLAGA", "Malaga, Spain", "lodz", "Lodz, Poland", "Łódź", "Lodz, Poland",
                "dusseldorf", "Düsseldorf, Germany", "milan, it", "Milan, Italy", "halle germany", "Halle, North Rhine-Westphalia, Germany")
                .forEach((text, city) -> {
                    field().fill(text);
                    assertThat(found().first()).hasText(city);
                });
    }

    /** First the names that start like this, then the ones with a word that does. The order of the server, that has Cluj before Naples, is for the others. */
    @Test
    void theNamesThatStartWithTheTextAreFirst() {
        openTheMenu();
        field().fill("nap");
        assertThat(found()).hasText(new String[] {"Naples, Italy", "Cluj-Napoca, Romania"});
        field().fill("cluj nap");
        assertThat(found()).hasText(new String[] {"Cluj-Napoca, Romania"});
        field().fill("ma");
        assertThat(found()).hasText(new String[] {"Mainz, Germany", "Malaga, Spain"});
    }

    /** As in "Frankfurt am Main": who writes the whole name finds the city too. */
    @Test
    void aLongerNameFindsTheCityThatItStartsWith() {
        openTheMenu();
        field().fill("Augsburg am Lech");
        assertThat(found()).hasText(new String[] {"Augsburg, Germany"});
        field().fill("Augsburger");
        assertThat(page.locator("#no-city")).isVisible();
    }

    @Test
    void neverMoreThanEight() {
        page.route("**/cities", route -> route.fulfill(new Route.FulfillOptions().setContentType("application/json").setBody("["
                + String.join(",", Collections.nCopies(30, "{\"key\":\"" + AUGSBURG + "\",\"name\":\"Augsburg, Germany\"}")) + "]")));
        openTheMenu();
        field().fill("augs");
        assertThat(found()).hasCount(8);
    }

    @Test
    void twoCitiesWithOneNameSayTheirRegion() {
        openTheMenu();
        field().fill("halle");
        assertThat(found()).hasText(new String[] {"Halle, North Rhine-Westphalia, Germany", "Halle, Saxony-Anhalt, Germany"});
        found().last().click();
        assertThat(chips()).hasText(new String[] {"Halle, Saxony-Anhalt, Germany"});
        assertThat(cards()).hasText(new String[] {"Developer 6"});
    }

    @Test
    void theKeyboardIsEnough() {
        page.locator("summary:has(#places-chosen)").focus();
        page.keyboard().press("Enter");
        page.keyboard().press("Tab");
        assertThat(field()).isFocused();
        page.keyboard().type("ma");
        assertThat(active()).hasText("Mainz, Germany");
        assertThat(field()).hasAttribute("aria-activedescendant", "found-city-0"); // what a screen reader says
        page.keyboard().press("ArrowDown");
        assertThat(active()).hasText("Malaga, Spain");
        assertThat(field()).hasAttribute("aria-activedescendant", "found-city-1");
        page.keyboard().press("ArrowDown"); // after the last one there is the first again
        assertThat(active()).hasText("Mainz, Germany");
        page.keyboard().press("ArrowUp");
        assertThat(active()).hasText("Malaga, Spain");
        page.keyboard().press("Enter");
        assertThat(chips()).hasText(new String[] {"Malaga, Spain"});
        assertThat(count()).hasText("1");

        page.keyboard().press("Tab");
        assertThat(chip("Malaga, Spain")).isFocused();
        page.keyboard().press("Enter");
        assertThat(chips()).hasCount(0);
        assertThat(said()).hasText("Malaga, Spain removed");
        assertThat(field()).isFocused();
        assertThat(count()).hasText(Integer.toString(PLACES.length));
    }

    @Test
    void enterNeverSendsTheForm() {
        page.evaluate("() => window.samePage = true");
        openTheMenu();
        field().press("Enter");
        field().fill("xyz");
        assertThat(page.locator("#no-city")).isVisible();
        field().press("Enter");
        assertThat(field()).isFocused();
        assertThat(page).hasURL(home());
        assertThat(page.evaluate("() => window.samePage")).isEqualTo(true);
    }

    @Test
    void escClosesTheCitiesFirstAndThenTheMenu() {
        openTheMenu();
        field().fill("berl");
        assertThat(found()).hasCount(1);
        field().press("Escape");
        assertThat(found().first()).not().isVisible();
        assertThat(field()).hasAttribute("aria-expanded", "false");
        assertThat(field()).isFocused();
        assertThat(field()).hasValue("berl");
        field().press("ArrowDown"); // they come back
        assertThat(found().first()).isVisible();

        field().press("Escape");
        field().press("Escape");
        assertThat(field()).not().isVisible();
        assertThat(page.locator("summary:has(#places-chosen)")).isFocused();
        openTheMenu();
        assertThat(field()).hasValue("");
    }

    @Test
    void theCitiesFoundCloseWhenTheFocusGoesAway() {
        openTheMenu();
        field().fill("berl");
        assertThat(found().first()).isVisible();
        field().press("Tab");
        assertThat(found().first()).not().isVisible();
        assertThat(page.getByLabel("All countries")).isFocused();
    }

    @Test
    void aCityIsChosenWithTheMouse() {
        openTheMenu();
        field().fill("ma");
        found().nth(1).click();
        assertThat(chips()).hasText(new String[] {"Malaga, Spain"});
        assertThat(field()).isVisible(); // the menu stays open for another one
        assertThat(field()).isFocused();
        assertThat(count()).hasText("1");
    }

    // The chosen cities

    @Test
    void theChosenCitiesAreAlsoTheOnesOfTheList() {
        openTheMenu();
        choose("augsb");
        choose("berl");
        assertThat(chips()).hasText(new String[] {"Berlin, Germany", "Augsburg, Germany"});
        assertThat(mainCity("Berlin")).isChecked();
        assertThat(count()).hasText("5");
        mainCity("Milan").check();
        assertThat(chips()).hasText(new String[] {"Berlin, Germany", "Milan, Italy", "Augsburg, Germany"});
        assertThat(count()).hasText("6");
        assertThat(page).hasURL(Pattern.compile("cities=Berlin,Milan," + AUGSBURG + "$"));

        field().fill("berl"); // chosen: not to choose again, and not "No city found"
        assertThat(page.locator("#same-city")).hasText("Berlin, Germany is already chosen.");
        assertThat(found().first()).not().isVisible();
        assertThat(page.locator("#no-city")).not().isVisible();

        chip("Berlin, Germany").click(); // with the text still in the field
        assertThat(chip("Milan, Italy")).isFocused();
        assertThat(field()).isVisible(); // the button that was clicked is gone, but the click was in the menu
        assertThat(mainCity("Berlin")).not().isChecked();
        assertThat(count()).hasText("3");
        mainCity("Milan").uncheck();
        assertThat(chips()).hasText(new String[] {"Augsburg, Germany"});
        assertThat(count()).hasText("2");

        chip("Augsburg, Germany").click();
        assertThat(count()).hasText(Integer.toString(PLACES.length));
        assertThat(page.getByLabel("Some cities")).isChecked(); // as when the last one is taken away in the list
        choose("augsb"); // its box was already there
        assertThat(page).hasURL(Pattern.compile("cities=" + AUGSBURG + "$"));
    }

    @Test
    void theListDoesNotMoveWithTheFirstCity() {
        openTheMenu();
        page.getByLabel("Some cities").check();
        mainCity("Graz").scrollIntoViewIfNeeded();
        double before = mainCity("Graz").boundingBox().y;
        mainCity("Graz").check();
        assertThat(chips()).hasText(new String[] {"Graz, Austria"});
        assertThat(mainCity("Graz").boundingBox().y).isEqualTo(before);
    }

    @Test
    void theCitiesOfBeforeDoNotComeBackWithANewOne() {
        openTheMenu();
        choose("berl");
        page.getByLabel("All countries").check();
        assertThat(chips()).hasCount(0);
        assertThat(count()).hasText(Integer.toString(PLACES.length));

        choose("augsb");
        assertThat(chips()).hasText(new String[] {"Augsburg, Germany"});
        assertThat(count()).hasText("2");
    }

    @Test
    void theNextVisitHasTheSameCities() {
        openTheMenu();
        choose("augsb");
        choose("berl");
        assertThat(count()).hasText("5");
        for (Runnable again : List.<Runnable>of(() -> page.reload(), () -> page.navigate(home()))) {
            again.run();
            assertThat(count()).hasText("5");
            openTheMenu();
            assertThat(chips()).hasText(new String[] {"Berlin, Germany", "Augsburg, Germany"});
        }
        chip("Augsburg, Germany").click();
        assertThat(count()).hasText("3");
    }

    // Nothing found

    @Test
    void aNameInAnotherLanguageIsNotFoundAndTheButtonGoesToTheCountries() {
        openTheMenu();
        for (String text : List.of("Milano", "italy", "saxony", "Gdinya")) {
            field().fill(text);
            assertThat(page.locator("#no-city span:visible")).hasText("No city found. Try the English name.");
            assertThat(said()).hasText("No city found. Try the English name.");
        }

        page.getByText("Search a whole country").click();
        assertThat(page.getByLabel("Some countries")).isChecked();
        assertThat(page.getByLabel("Austria")).isFocused();
        assertThat(page.locator("#no-city")).not().isVisible();
        assertThat(field()).hasValue("");
        page.getByLabel("Italy").check();
        assertThat(page.locator("#places-chosen")).hasText("Italy");
    }

    /** The name is right: nobody has to look for another one. */
    @Test
    void aCityWithoutJobsOnlySaysThatThereAreNone() {
        openTheMenu();
        for (String text : List.of("Gdynia", "gdynia, poland", "London")) {
            field().fill(text);
            assertThat(page.locator("#no-city span:visible")).hasText("No open jobs in this city.");
            assertThat(said()).hasText("No open jobs in this city.");
        }
        assertThat(page.getByText("Search a whole country")).isVisible();

        field().fill("Milano");
        assertThat(page.locator("#no-city")).not().isVisible();
        assertThat(page.locator("#no-city span:visible")).hasText("No city found. Try the English name.");
        field().fill("");
        assertThat(page.locator("#no-city")).not().isVisible();
    }

    /** The answer for "Gdynia" arrives when the field already says "Milan". */
    @Test
    void anAnswerForAnOlderTextIsForgotten() {
        List<Route> onItsWay = new ArrayList<>();
        page.route("**/cities/known?*", onItsWay::add);
        openTheMenu();
        field().fill("Gdynia");
        page.waitForCondition(() -> onItsWay.size() == 1);
        field().fill("Milan");
        assertThat(found()).hasText(new String[] {"Milan, Italy"});
        Response late = page.waitForResponse("**/cities/known?*", onItsWay.getFirst()::resume);
        late.finished();
        page.evaluate("() => new Promise(done => setTimeout(done))");
        assertThat(found()).hasText(new String[] {"Milan, Italy"});
        assertThat(page.locator("#no-city")).not().isVisible();
    }

    @Test
    void withoutAnAnswerOnTheNameTheFieldOffersOnlyTheCountries() {
        page.route("**/cities/known?*", Route::abort);
        openTheMenu();
        field().fill("Gdynia");
        assertThat(page.getByText("Search a whole country")).isVisible();
        assertThat(page.locator("#no-city span:visible")).hasCount(0);
        assertThat(said()).hasText("");
    }

    /** On a slow or broken connection "No city found" would be false. */
    @Test
    void withoutTheCitiesTheFieldDoesNotSayThatThereAreNone() {
        List<Route> onItsWay = new ArrayList<>();
        page.route("**/cities", onItsWay::add);
        openTheMenu();
        field().fill("augsb");
        page.waitForCondition(() -> onItsWay.size() == 1);
        assertThat(page.locator("#no-city")).not().isVisible();
        assertThat(page.locator("#no-cities")).not().isVisible();

        onItsWay.getFirst().fulfill(new Route.FulfillOptions().setStatus(503));
        assertThat(page.locator("#no-cities")).containsText("Could not load the cities.");
        assertThat(page.locator("#no-city")).not().isVisible();

        page.unroute("**/cities");
        page.getByText("Try again").click();
        assertThat(found()).hasText(new String[] {"Augsburg, Germany"});
        assertThat(page.locator("#no-cities")).not().isVisible();
        assertThat(field()).isFocused();
    }

    @Test
    void theCitiesAreAskedOnlyOnceAndOnlyIfTheMenuOpens() {
        List<String> asked = new ArrayList<>();
        page.onRequest(request -> {
            if (request.url().endsWith("/cities")) {
                asked.add(request.url());
            }
        });
        page.reload();
        page.locator("summary:has(#languages-chosen)").click();
        assertThat(asked).isEmpty();
        openTheMenu();
        choose("augsb");
        page.keyboard().press("Escape");
        openTheMenu();
        choose("berl");
        assertThat(asked).hasSize(1);
    }

    @Test
    void aNameIsNeverReadAsHtml() {
        String name = "<img src=x onerror='window.broken = true'> \\\"Quoted\\\" & 'Co', Germany";
        page.route("**/cities", route -> route.fulfill(new Route.FulfillOptions().setContentType("application/json")
                .setBody("[{\"key\":\"\\\"]<b>'\",\"name\":\"" + name + "\"}]")));
        openTheMenu();
        field().fill("quoted");
        assertThat(found()).hasText(new String[] {name.replace("\\", "")});
        field().press("Enter");
        assertThat(chips()).hasText(new String[] {name.replace("\\", "")});
        assertThat(page.locator("#filters img")).hasCount(0);
        assertThat(page.evaluate("() => window.broken")).isNull();
        chips().first().click();
        assertThat(chips()).hasCount(0);
    }

    // The list

    /** It was saved when the city had some. */
    @Test
    void aCityWithoutJobsStaysAndTheListOffersItsCountry() {
        page.navigate(home() + "?where=CITIES&cities=" + BERGAMO + "&levels=JUNIOR&days=7");
        assertThat(count()).hasText("0");
        assertThat(page.locator("#list .empty")).containsText("No jobs in Bergamo with these filters today.");
        openTheMenu();
        assertThat(chips()).hasText(new String[] {"Bergamo, Italy"});
        choose("milan");
        assertThat(chips()).hasText(new String[] {"Milan, Italy", "Bergamo, Italy"});
        assertThat(count()).hasText("1");
        chip("Milan, Italy").click();
        assertThat(count()).hasText("0");
        page.keyboard().press("Escape");

        page.getByText("See the jobs in all of Italy").click();
        assertThat(page).hasURL(Pattern.compile("where=COUNTRIES&countries=IT&levels=JUNIOR&days=7$"));
        assertThat(cards()).hasText(new String[] {"Developer 12", "Developer 14"});
        assertThat(page.locator("#period a[aria-current]")).hasText("Last 7 days");
        assertThat(page.locator("#list .empty")).hasCount(0);
    }

    // Other browsers

    @Test
    void withoutScriptsTheChosenCitiesAreBoxes() {
        try (BrowserContext withoutScripts = newVisitor(new Browser.NewContextOptions().setJavaScriptEnabled(false))) {
            Page plain = withoutScripts.newPage();
            plain.navigate(home() + "?where=CITIES&cities=" + AUGSBURG + ",Berlin");
            plain.locator("summary:has(#places-chosen)").click();
            assertThat(plain.locator("#find-city")).not().isVisible();
            Locator augsburg = plain.getByLabel("Augsburg, Germany");
            assertThat(augsburg).isVisible();
            assertThat(augsburg).isChecked();
            assertThat(plain.getByLabel("Berlin", new Page.GetByLabelOptions().setExact(true))).isChecked();

            augsburg.uncheck();
            plain.locator("#filters").evaluate("form => form.submit()"); // the button is there, but Playwright cannot see what is in a noscript
            assertThat(plain.locator("#count strong")).hasText("3");
            plain.locator("summary:has(#places-chosen)").click();
            assertThat(plain.getByText("Other cities")).not().isVisible();
        }
    }

    @Test
    void onAVeryNarrowScreenNothingGoesOut() {
        page.setViewportSize(320, 640);
        openTheMenu();
        field().fill("halle");
        assertThat(found()).hasCount(2);
        assertThatNothingGoesOut();
        assertThat(found().last()).isInViewport();
        field().press("Enter");
        choose("cluj");
        field().fill("nowhere");
        assertThat(page.locator("#no-city")).isVisible();
        assertThatNothingGoesOut();
    }

    private void assertThatNothingGoesOut() {
        assertThat(page.evaluate("""
                () => [document.documentElement, document.querySelector('.menu[open] > div')]
                    .map(box => box.scrollWidth - box.clientWidth)""")).isEqualTo(List.of(0, 0));
    }

    // What there is in the page

    private BrowserContext newVisitor(Browser.NewContextOptions options) {
        BrowserContext context = local.browser().newContext(options);
        context.setDefaultTimeout(PATIENCE.toMillis());
        context.onWebError(mistake -> mistakes.add(mistake.error()));
        return context;
    }

    private void openTheMenu() {
        page.locator("summary:has(#places-chosen)").click();
    }

    /** The first city that is found. */
    private void choose(String text) {
        field().fill(text);
        assertThat(found().first()).isVisible();
        field().press("Enter");
        assertThat(field()).hasValue("");
    }

    private Locator field() {
        return page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Search a city"));
    }

    private Locator found() {
        return page.locator("#found-cities li:visible");
    }

    /** The one that Enter chooses. */
    private Locator active() {
        return page.locator("#found-cities [aria-selected=true]");
    }

    private Locator chips() {
        return page.locator("#chosen-cities button");
    }

    private Locator chip(String city) {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Remove " + city));
    }

    private Locator mainCity(String name) {
        return page.getByLabel(name, new Page.GetByLabelOptions().setExact(true));
    }

    private Locator said() {
        return page.locator("#city-said");
    }

    private Locator count() {
        return page.locator("#count strong");
    }

    private Locator cards() {
        return page.locator("#list .card h2 a");
    }

    private String home() {
        return "http://localhost:" + port + "/";
    }
}
