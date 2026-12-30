package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.net.URI;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.ProgrammingLanguage;
import io.github.luigiiorio.jobfinder.analysis.ReadingStatusRepository;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** The home page on a real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ResultsControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T06:00:10Z");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AnalysisRepository analysisRepository;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    ReadingStatusRepository readingStatusRepository;

    @Autowired
    SiteCopy siteCopy;

    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
        readingStatusRepository.deleteAll();
    }

    @Test
    void showsTheAnalyzedPostingsNewestFirst() throws Exception {
        analyzed(save(1, "Java <Developer>", "2026-12-01T10:00:00Z"));
        analyzed(save(2, "Go Developer", "2026-12-05T10:00:00Z"));
        save(3, "Waiting Developer", "2026-12-06T10:00:00Z");

        MadeUpAd closed = save(4, "Closed Developer", "2026-12-07T10:00:00Z");
        analyzed(closed);
        closed.closed(NOW).arrivesIn(siteCopy);

        MadeUpAd changed = save(5, "Changed Developer", "2026-12-08T10:00:00Z");
        analyzed(changed);
        changed.withText("A new text").arrivesIn(siteCopy);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("JobFinder", "Beta", "Spend your time applying, not scrolling.", "What other job sites show you", "What the ad really asks for", "Polish, C1",
                        "See the difference", "<strong>3</strong>", "jobs", ">All</a>", "Last 7 days", "Last 24 hours", "Changed Developer", "Go Developer", "N26", "Berlin (Germany)", "title=\"Published 5 Dec 2026\"", "2+ years", "Java &lt;Developer&gt;",
                        "class=\"ad\"", "Changed Developer", "the AI has not read the new text yet")))
                .andExpect(content().string(not(containsString("Waiting Developer"))))
                .andExpect(content().string(not(containsString("waiting for analysis"))))
                .andExpect(content().string(not(containsString("Closed Developer"))));
    }

    @Test
    void theExampleOfTheFirstVisitGoesAwayWithAFilterOrWithTheX() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(containsString("What the ad really asks for")));
        Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("levels", "MID")).andReturn().getResponse().getCookie("filters");
        Cookie closed = mockMvc.perform(post("/welcome/close").with(csrf())).andExpect(redirectedUrl("/")).andReturn().getResponse().getCookie("welcome");
        for (Cookie cookie : List.of(filters, closed)) {
            mockMvc.perform(get("/").cookie(cookie))
                    .andExpect(content().string(not(containsString("What the ad really asks for"))))
                    .andExpect(content().string(not(containsString("Spend your time applying"))))
                    .andExpect(content().string(containsString("See the difference")));
        }
    }

    /** Who comes from the page of a city goes there with the next page, or with "Last 24 hours". */
    @Test
    void theExampleIsNotThereWhenTheAddressHasFilters() throws Exception {
        mockMvc.perform(get("/?where=CITIES&cities=Berlin&days=1")).andExpect(content().string(not(containsString("Spend your time applying"))));
        mockMvc.perform(get("/?where=COUNTRIES&days=1")).andExpect(content().string(containsString("Spend your time applying")));
    }

    @Test
    void theTitleIsWithoutTheGenders() throws Exception {
        MadeUpAd ad = save(1, "Java Developer (m/f/d)", "2026-12-01T10:00:00Z");
        analyzed(ad);
        for (String page : List.of("/", "/postings/" + ad.id())) {
            mockMvc.perform(get(page)).andExpect(content().string(containsString("Java Developer<"))).andExpect(content().string(not(containsString("m/f/d"))));
        }
    }

    /** As online until the keys of Google and GitHub are saved. */
    @Test
    void withoutTheKeysOfTheLoginApplyStillOpensTheAd() throws Exception {
        MadeUpAd posting = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        for (String page : List.of("/", "/postings/" + posting.id())) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder("href=\"/postings/1/original\"", ">Apply</a>")))
                    .andExpect(content().string(not(containsString(">Hide<"))));
        }
        mockMvc.perform(get("/postings/1/original")).andExpect(redirectedUrl("https://example.com/1"));
        mockMvc.perform(get("/postings/999/original")).andExpect(status().isNotFound());
    }

    @Test
    void applyOnAClosedAdSaysIt() throws Exception {
        MadeUpAd ad = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(ad);
        ad.closed(NOW).arrivesIn(siteCopy);

        mockMvc.perform(get("/postings/1/original")).andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("This job is closed", "Java Developer", "N26", "See all the jobs", "https://example.com/1")));
        mockMvc.perform(post("/postings/1/apply").with(csrf())).andExpect(redirectedUrl("/postings/1/original"));
    }

    /** Another tab chose other filters after this one: the links and the forms of this one keep its own. */
    @Test
    void twoTabsHaveTheirOwnFilters() throws Exception {
        analyzed(save(1, "Senior Developer", "2026-12-01T10:00:00Z"), Seniority.SENIOR);
        analyzed(save(2, "Junior Developer", "2026-12-01T10:00:00Z"), Seniority.JUNIOR);
        String senior = mockMvc.perform(post("/filters").with(csrf()).param("levels", "SENIOR")).andReturn().getResponse().getRedirectedUrl();
        Cookie saved = mockMvc.perform(post("/filters").with(csrf()).param("levels", "JUNIOR")).andReturn().getResponse().getCookie("filters");

        mockMvc.perform(get(senior).cookie(saved)).andExpect(content().string(stringContainsInOrder("value=\"SENIOR\" checked",
                        "href=\"/?where=EVERYWHERE&amp;levels=SENIOR&amp;days=7\"", "Senior Developer")))
                .andExpect(content().string(not(containsString("Junior Developer"))));
        mockMvc.perform(get("/?where=EVERYWHERE").cookie(saved)).andExpect(content().string(containsString("Senior Developer"))); // without filters
        mockMvc.perform(get("/").cookie(saved)).andExpect(content().string(not(containsString("Senior Developer")))); // the last ones chosen
    }

    @Test
    void theAddressHoldsEveryFilter() throws Exception {
        String address = mockMvc.perform(post("/filters").with(csrf()).param("where", "CITIES").param("cities", "The Hague", "Malaga").param("languages", "English", "Polish")
                .param("workModes", "REMOTE", "HYBRID")).andReturn().getResponse().getRedirectedUrl();
        mockMvc.perform(get(URI.create(address))).andExpect(content().string(stringContainsInOrder("value=\"The Hague\" checked", "value=\"Malaga\" checked",
                "value=\"Polish\" checked", "value=\"REMOTE\" checked", "value=\"HYBRID\" checked")));
    }

    /** Or, after "back", the browser puts its old choices in the form, and the list follows the ones of the address. */
    @Test
    void theBrowserDoesNotFillInTheFilters() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(matchesPattern("(?s).*<form [^>]*id=\"filters\"[^>]*autocomplete=\"off\".*")));
    }

    /** Sent by hand: once it was saved, and the home page stayed broken. */
    @Test
    void anEmptyFilterIsNoFilter() throws Exception {
        Cookie saved = mockMvc.perform(post("/filters").with(csrf()).param("workModes", " ").param("relocation", " ").param("levels", " "))
                .andReturn().getResponse().getCookie("filters");
        Cookie broken = new Cookie("filters", Base64.getUrlEncoder().encodeToString("{\"workModes\":[null],\"cities\":[null]}".getBytes()));
        for (Cookie cookie : List.of(saved, broken)) {
            mockMvc.perform(get("/").cookie(cookie)).andExpect(status().isOk()).andExpect(content().string(containsString("</html>")));
        }
    }

    @Test
    void canShowOnlyTheNewJobs() throws Exception {
        analyzed(save(1, "Old Developer", "2020-01-01T10:00:00Z"));
        analyzed(save(2, "New Developer", Instant.now().minusSeconds(3600).toString()));

        mockMvc.perform(get("/").param("days", "7"))
                .andExpect(content().string(containsString("New Developer")))
                .andExpect(content().string(containsString("<a href=\"/?where=EVERYWHERE&amp;days=7\" aria-current=\"page\">Last 7 days</a>")))
                .andExpect(content().string(not(containsString("Old Developer"))));
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder("New Developer", "Old Developer")));
    }

    @Test
    void theOtherLanguagesAreInAMenuUnlessTheyAreChosen() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("Languages I speak",
                ">English<", ">German<", ">French<", ">Spanish<", ">Italian<", ">Dutch<", "More languages", ">Polish<", ">Swedish<")));

        Cookie polish = mockMvc.perform(post("/filters").with(csrf()).param("languages", "English", "Polish")).andReturn().getResponse().getCookie("filters");
        String page = mockMvc.perform(get("/").cookie(polish)).andExpect(content().string(stringContainsInOrder(">Dutch<", ">Polish<", "More languages", ">Swedish<")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).containsOnlyOnce("value=\"Polish\"");
    }

    @Test
    void eachBrowserKeepsItsOwnFilters() throws Exception {
        analyzed(save(1, "Berlin Developer", "2026-12-01T10:00:00Z")); // no level, no languages

        Cookie mine = mockMvc.perform(post("/filters").with(csrf()).param("where", "CITIES").param("cities", "Berlin", "Atlantis").param("countries", "IT")
                        .param("levels", "JUNIOR", "MID").param("languages", "English").param("workModes", "REMOTE")
                        .param("relocation", "OPEN_TO_RELOCATION"))
                .andExpect(redirectedUrl("/?where=CITIES&cities=Berlin&levels=JUNIOR,MID&languages=English&workModes=REMOTE&relocation=OPEN_TO_RELOCATION"))
                .andExpect(cookie().httpOnly("filters", true)).andExpect(cookie().secure("filters", false))
                .andReturn().getResponse().getCookie("filters");
        assertThat(mine.getMaxAge()).isEqualTo(365 * 24 * 3600);

        mockMvc.perform(get("/").cookie(mine)).andExpect(content().string(stringContainsInOrder(">Berlin</span></summary>",
                "value=\"MID\" checked", ">English</span></summary>", "value=\"REMOTE\" checked", "value=\"OPEN_TO_RELOCATION\"", "checked", "Relocation welcome</label>", "Only jobs that say it",
                "<strong>0</strong>", "Clear filters", "No jobs in Berlin with these filters")));
        // Another visitor, with another browser: nothing of mine
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("All countries</span></summary>", "<strong>1</strong>", "Berlin Developer")));
    }

    /** The list in front of the visitor stays the one of the last 7 days. */
    @Test
    void aFilterDoesNotChangeThePeriod() throws Exception {
        mockMvc.perform(post("/filters").with(csrf()).param("days", "7").param("levels", "JUNIOR")).andExpect(redirectedUrl("/?where=EVERYWHERE&levels=JUNIOR&days=7"));
        mockMvc.perform(get("/?days=7")).andExpect(content().string(stringContainsInOrder("id=\"filters\"", "name=\"days\" value=\"7\"", "id=\"clear\"", "name=\"days\" value=\"7\"")));
    }

    @Test
    void saysHowManyJobsDoNotSayWhatIsAsked() throws Exception {
        analyzed(save(1, "Junior Developer", "2026-12-01T10:00:00Z"), Seniority.JUNIOR);
        analyzed(save(2, "Silent Developer", "2026-12-01T10:00:00Z"));
        Cookie junior = mockMvc.perform(post("/filters").with(csrf()).param("levels", "JUNIOR")).andReturn().getResponse().getCookie("filters");

        mockMvc.perform(get("/?days=36500").cookie(junior)).andExpect(content().string(stringContainsInOrder("<strong>1</strong>",
                        "1 more job doesn't say the level.", "href=\"/?where=EVERYWHERE&amp;levels=JUNIOR&amp;days=36500&amp;more=true\">Show it</a>")))
                .andExpect(content().string(not(containsString("Silent Developer"))));
        mockMvc.perform(get("/?more=true").cookie(junior)).andExpect(content().string(stringContainsInOrder("<strong>1</strong>",
                "href=\"/?where=EVERYWHERE&amp;levels=JUNIOR&amp;more=true#not-said\"", "Leave", "Junior Developer", "id=\"not-said\"", "Silent Developer")));
    }

    /** A page opened before the update of December 2026. */
    @Test
    void theOldFiltersStillWork() throws Exception {
        analyzed(save(1, "Berlin Developer", "2026-12-01T10:00:00Z"), Seniority.JUNIOR, "Java");

        Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("where", "EVERYWHERE").param("locationMode", "STRICT").param("minYears", "5")
                        .param("maxYears", "").param("yearsMode", "WEAK").param("levels", "JUNIOR").param("relocationMode", "OFF"))
                .andExpect(redirectedUrl("/?where=EVERYWHERE&levels=JUNIOR")).andReturn().getResponse().getCookie("filters");
        mockMvc.perform(get("/").cookie(filters)).andExpect(status().isOk()).andExpect(content().string(stringContainsInOrder("<strong>1</strong>", "Berlin Developer")));
    }

    @Test
    void onHttpsTheFiltersNeverTravelWithoutEncryption() throws Exception {
        mockMvc.perform(post("/filters").with(csrf()).secure(true)).andExpect(cookie().secure("filters", true));
    }

    @Test
    void theAdIsOneBlockWithTheFactsTheirSentencesAndTheTextWithoutScripts() throws Exception {
        MadeUpAd posting = MadeUpAd.of(1, "Go <Developer>", Instant.parse("2026-12-01T10:00:00Z"))
                .withText("<h2>About</h2><p onclick=\"x()\">Good <b>job</b></p><script>alert(1)</script><img src=\"x\">")
                .arrivesIn(siteCopy);
        analyzed(posting, Seniority.MID, "A1", "A2", "A3", "A4", "A5", "A6", "A7");

        for (String page : List.of("/", "/postings/" + posting.id())) {
            mockMvc.perform(get(page)).andExpect(status().isOk())
                    .andExpect(content().string(stringContainsInOrder("class=\"ad\"", "Go &lt;Developer&gt;", "N26", "Berlin (Germany)", "Apply",
                            "Level", "Mid", "Years", "2+ years", "<q>2+ years</q>",
                            "Not stated: ", "programming language, languages, work mode, relocation, contract", "A7", "<p>Good <b>job</b></p>")))
                    .andExpect(content().string(not(containsString("alert(1)"))))
                    .andExpect(content().string(not(matchesPattern("(?s).*<img(?! src=\"/favicon\\.svg\\?v=).*")))); // only the logo
        }
        mockMvc.perform(get("/postings/" + posting.id())).andExpect(content().string(containsString("noindex")));
        mockMvc.perform(get("/")).andExpect(content().string(containsString("href=\"/postings/" + posting.id() + "\"")));
    }

    @Test
    void theYearsAreAlwaysInTheTable() throws Exception {
        MadeUpAd silent = save(1, "Go Developer", "2026-12-01T10:00:00Z");
        siteCopy.receive(silent.read(new Facts(true, List.of("DE"), List.of(), null, null, List.of("English"), null, null, null, List.of(), Map.of()), NOW));

        mockMvc.perform(get("/postings/" + silent.id())).andExpect(content().string(stringContainsInOrder(">Years</dt>", "Not stated</span>",
                ">Languages</dt>", "Not stated: ", "level, programming language, work mode, relocation, contract")));
    }

    @Test
    void thePartsOfTheAdStayAsTheVisitorLeftThem() throws Exception {
        MadeUpAd posting = save(1, "Go Developer", "2026-12-01T10:00:00Z");
        analyzed(posting, Seniority.MID, "Go");
        String summary = "data-part=\"summary\"";
        String text = "data-part=\"text\"";

        for (String page : List.of("/", "/postings/" + posting.id(), "/postings/" + posting.id() + "/panel")) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder(summary + " open=\"open\"", text + " open=\"open\"")));
            mockMvc.perform(get(page).cookie(new Cookie("closed-parts", "text")))
                    .andExpect(content().string(stringContainsInOrder("Apply", summary + " open=\"open\"", text + ">")));
            mockMvc.perform(get(page).cookie(new Cookie("closed-parts", "summary.text")))
                    .andExpect(content().string(stringContainsInOrder("Apply", summary + ">", text + ">")));
        }
    }

    /** Every place is an ad: the page of one of them names the others. */
    @Test
    void thePageOfAnAdHasTheSameLevelAsItsCard() throws Exception {
        MadeUpAd berlin = save(1, "Go Developer", "2026-12-01T10:00:00Z");
        analyzed(berlin, Seniority.MID, "Go");
        MadeUpAd other = save(2, "Go Developer", "2026-12-02T10:00:00Z");
        analyzed(other, Seniority.SENIOR, "Go");

        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("2 places", "Senior")));
        mockMvc.perform(get("/postings/" + berlin.id())).andExpect(content().string(
                stringContainsInOrder("Level", "Senior", "Estimated by AI, from the ads of the same job", "Also in", "/postings/" + other.id())));
    }

    /** What a visitor sees after a wrong address. MockMvc does not go there on its own. */
    @Test
    void anErrorHasAPageOfTheSite() throws Exception {
        for (var error : Map.of(404, "This page does not exist", 400, "This page cannot be opened", 500, "Something went wrong").entrySet()) {
            mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, error.getKey()))
                    .andExpect(status().is(error.getKey()))
                    .andExpect(content().string(stringContainsInOrder("<img src=\"/favicon.svg?v=", "href=\"/how-jobfinder-works\"", error.getValue(), "See all the jobs", "Made by")));
        }
    }

    /**
     * Light or dark: the script is in the head and does not wait, so it runs before the page is drawn. The button is hidden until
     * the script shows it. The page is the same for everybody, because the choice stays in the browser (ThemeTest has the rest).
     */
    @Test
    void everyPageHasTheButtonForLightOrDark() throws Exception {
        MadeUpAd posting = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        String[] button = {"<script src=\"/theme.js?v=", "</head>", "<nav class=\"top\"",
                "<button type=\"button\" class=\"theme\" id=\"theme\" aria-label=\"Dark theme\" aria-pressed=\"false\" hidden>", "</nav>"};

        for (String page : List.of("/", "/postings/" + posting.id(), "/how-jobfinder-works", "/contact", "/feedback", "/privacy")) {
            mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(content().string(stringContainsInOrder(button)))
                    .andExpect(content().string(not(containsString("data-theme"))));
        }
        mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404))
                .andExpect(content().string(stringContainsInOrder(button)));
        mockMvc.perform(get("/theme.js")).andExpect(status().isOk()).andExpect(header().string("Content-Type", containsString("javascript")));
        mockMvc.perform(get("/privacy")).andExpect(content().string(stringContainsInOrder("<strong>theme</strong>", "never sent to us")));
    }

    @Test
    void aSharedLinkHasATitleADescriptionAndAPicture() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("<title>JobFinder - Developer jobs in Europe</title>",
                "name=\"description\"", "og:image", "https://jobfinderfordevs.com/preview.png", "favicon", "<img src=\"/favicon.svg?v=")));
        for (String file : List.of("/favicon.ico", "/favicon.svg", "/apple-touch-icon.png", "/preview.png")) {
            mockMvc.perform(get(file)).andExpect(status().isOk());
        }
    }

    /** Search engines read them without a login. Every page of the map must exist, and want to be found. The lists want it only with some jobs (ListPageTest). */
    @Test
    void searchEnginesFindTheMapOfTheFixedPages() throws Exception {
        mockMvc.perform(get("/robots.txt")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sitemap: https://jobfinderfordevs.com/sitemap.xml")));
        String map = mockMvc.perform(get("/sitemap.xml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> pages = Pattern.compile("<loc>https://jobfinderfordevs.com(/[^<]*)</loc>").matcher(map).results().map(page -> page.group(1)).toList();
        assertThat(pages).contains("/", "/how-jobfinder-works", "/contact", "/privacy");
        for (String page : pages) {
            mockMvc.perform(get(page)).andExpect(status().isOk());
            if (!page.startsWith("/jobs/")) {
                mockMvc.perform(get(page)).andExpect(content().string(not(containsString("noindex"))));
            }
        }
    }

    /** Without it a search engine can choose the address of the site as its name. */
    @Test
    void theHomePageSaysTheNameOfTheSite() throws Exception {
        String home = mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertThat(JsonMapper.shared().readTree(Jsoup.parse(home).select("script[type=application/ld+json]").html()))
                .isEqualTo(JsonMapper.shared().readTree("""
                        {"@context": "https://schema.org", "@type": "WebSite", "name": "JobFinder", "url": "https://jobfinderfordevs.com/"}"""));
        mockMvc.perform(get("/jobs/berlin")).andExpect(content().string(not(containsString("ld+json"))));
    }

    /** The same page can have many addresses, for example the ones with what LinkedIn adds to a link: search engines must keep the one of the map. */
    @Test
    void everyPageOfTheMapSaysItsOnlyAddressAndHasItsOwnTitle() throws Exception {
        String map = mockMvc.perform(get("/sitemap.xml")).andReturn().getResponse().getContentAsString();
        List<String> addresses = Jsoup.parse(map, Parser.xmlParser()).select("loc").eachText();
        List<String> titles = new ArrayList<>();
        List<String> descriptions = new ArrayList<>();
        for (String address : addresses) {
            String page = mockMvc.perform(get(address.substring("https://jobfinderfordevs.com".length())).param("utm_source", "somebody"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(Jsoup.parse(page).select("link[rel=canonical]").eachAttr("href")).containsExactly(address);
            assertThat(Jsoup.parse(page).select("h1")).as(address).hasSize(1);
            titles.add(Jsoup.parse(page).title());
            descriptions.add(Jsoup.parse(page).select("meta[name=description]").attr("content"));
        }
        assertThat(titles).hasSizeGreaterThan(20).doesNotHaveDuplicates();
        assertThat(descriptions).doesNotHaveDuplicates().doesNotContain("");
    }

    @Test
    void aPostingThatWasNotAnalyzedHasNoPage() throws Exception {
        mockMvc.perform(get("/postings/" + save(1, "Waiting Developer", "2026-12-01T10:00:00Z").id()))
                .andExpect(status().isNotFound());
    }

    /** The README links to the page of a real ad, which one day will be closed. */
    @Test
    void aClosedPostingKeepsItsPageAndSaysThatItIsClosed() throws Exception {
        MadeUpAd closed = save(1, "Closed Developer", "2026-12-01T10:00:00Z");
        analyzed(closed);
        closed.closed(NOW).arrivesIn(siteCopy);

        mockMvc.perform(get("/postings/" + closed.id()))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("Closed Developer", "no longer on the company site")));
    }

    @Test
    void explainsHowTheAppWorks() throws Exception {
        String link = "href=\"/how-jobfinder-works\"";
        MadeUpAd posting = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        mockMvc.perform(get("/"))
                .andExpect(content().string(stringContainsInOrder(link)));
        mockMvc.perform(get("/postings/" + posting.id())).andExpect(content().string(containsString(link)));

        mockMvc.perform(get("/how-jobfinder-works"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("Beta", "JobFinder is new. If something looks wrong", "tell me", "One place", "Filters that work", "No surprises",
                        "id=\"filters\"", "Why these filters are different", "Level", "Languages I speak", "Work mode", "Relocation", "07:00 and 19:00",
                        "Can the AI be wrong?", "Estimated by AI", "Not stated", "Apply and hide")));
    }

    @Test
    void theContactPageIsLinkedAtTheTopOfEveryPage() throws Exception {
        MadeUpAd posting = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        for (String page : List.of("/", "/postings/" + posting.id(), "/how-jobfinder-works", "/contact")) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder("href=\"/contact\"", "Made by", "https://github.com/LuigiIorio/JobFinder\"")));
        }

        mockMvc.perform(get("/contact"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("mailto:luigi.iorio.dev@gmail.com",
                        "https://www.linkedin.com/in/luigiiorio/", "https://github.com/LuigiIorio")));
    }

    @Test
    void aProblemCanBeReportedFromEveryPageAndFromEveryAd() throws Exception {
        MadeUpAd posting = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        analyzed(posting);
        for (String page : List.of("/", "/postings/" + posting.id(), "/how-jobfinder-works", "/contact", "/privacy")) {
            mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder(">How it works</a>", ">Feedback</a>", ">Contact</a>", "href=\"/feedback\">Something wrong? Tell me</a>")));
        }
        for (String page : List.of("/", "/postings/" + posting.id())) {
            mockMvc.perform(get(page)).andExpect(content().string(containsString("href=\"/feedback?page=/postings/" + posting.id() + "\"")));
        }
    }

    @Test
    void saysThatThereIsNothingToShowYet() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(containsString("No new jobs here at the moment")));
        mockMvc.perform(get("/jobfinder.css")).andExpect(status().isOk());
    }

    @Test
    void saysWhenTheWorkModeComesFromTheJobBoard() throws Exception {
        MadeUpAd silent = save(1, "Silent Developer", "2026-12-01T10:00:00Z");
        MadeUpAd hybrid = MadeUpAd.of(2, "Hybrid Developer", Instant.parse("2026-12-02T10:00:00Z")).withWorkModeOnTheBoard(WorkMode.HYBRID)
                .arrivesIn(siteCopy);
        analyzed(silent);
        analyzed(hybrid);
        String note = "The company chose it on its job page";

        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("Hybrid Developer", "<li>Hybrid</li>", "Silent Developer")));
        mockMvc.perform(get("/postings/" + hybrid.id())).andExpect(content().string(stringContainsInOrder("Work mode", "Hybrid", note)));
        mockMvc.perform(get("/postings/" + silent.id())).andExpect(content().string(not(containsString(note))));
    }

    @Test
    void anAdThatIsNotClearSaysItInTheListAndShowsBothSentences() throws Exception {
        MadeUpAd ad = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), 3, Seniority.MID, List.of("English"), null, null, null,
                List.of("Java"), Map.of()).withDoubts(Seniority.SENIOR, Map.of(Fact.WORK_MODE, List.of(
                new Side(List.of("HYBRID"), "Hybrid", true), new Side(List.of("REMOTE"), "This is a <fully> remote role", false)))), NOW));

        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder("Mid or Senior", "class=\"unclear\"", "Work mode not clear")));
        mockMvc.perform(get("/postings/" + ad.id())).andExpect(content().string(stringContainsInOrder("Mid or Senior", ">Work mode</dt>",
                "The ad is not clear", "The job page says", "hybrid", "The text says", "remote", "This is a &lt;fully&gt; remote role", "Not stated: ")));
        for (String mode : List.of("HYBRID", "REMOTE")) {
            Cookie filters = mockMvc.perform(post("/filters").with(csrf()).param("workModes", mode).param("levels", "SENIOR")).andReturn()
                    .getResponse().getCookie("filters");
            mockMvc.perform(get("/").cookie(filters)).andExpect(content().string(containsString("Java Developer")));
        }
        Cookie onSite = mockMvc.perform(post("/filters").with(csrf()).param("workModes", "ONSITE")).andReturn().getResponse().getCookie("filters");
        mockMvc.perform(get("/").cookie(onSite)).andExpect(content().string(not(containsString("Java Developer"))));
    }

    @Test
    void theProgrammingLanguagesAreARowOfTheTable() throws Exception {
        MadeUpAd ad = save(1, "Java Developer", "2026-12-01T10:00:00Z");
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of(), null, null, List.of(), null, null, null, List.of(),
                List.of(new ProgrammingLanguage("Java", 3, false)),
                Map.of(Fact.PROGRAMMING_LANGUAGES, new Origin(Origin.Source.STATED, "At least 3 years of Java"))), NOW));

        mockMvc.perform(get("/postings/" + ad.id())).andExpect(content().string(stringContainsInOrder(">Programming language</dt>", "Java, 3+ years",
                "<q>At least 3 years of Java</q>", "Not stated: ", "level, languages")));
    }

    /** With the region only where the name alone is not enough, and a closed ad does not count. */
    @Test
    void theSearchKnowsTheCitiesWithOpenJobs() throws Exception {
        mockMvc.perform(get("/cities")).andExpect(status().isOk()).andExpect(content().json("[]", JsonCompareMode.STRICT));
        in("DE", save(1, "Java Developer", "2026-12-01T10:00:00Z"), "Augsburg");
        in("DE", save(2, "Go Developer", "2026-12-01T10:00:00Z"), "Augsburg", "Berlin");
        in("DE", save(3, "Kotlin Developer", "2026-12-01T10:00:00Z"), "Halle, Saxony-Anhalt");
        in("DE", save(4, "Rust Developer", "2026-12-01T10:00:00Z"), "Halle, North Rhine-Westphalia");
        MadeUpAd closed = save(5, "Python Developer", "2026-12-01T10:00:00Z");
        in("IT", closed, "Milano");
        closed.closed(NOW).arrivesIn(siteCopy);

        mockMvc.perform(get("/cities")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        [{"key": "2954172", "name": "Augsburg, Germany"}, {"key": "Berlin", "name": "Berlin, Germany"},
                         {"key": "2911520", "name": "Halle, North Rhine-Westphalia, Germany"}, {"key": "2911522", "name": "Halle, Saxony-Anhalt, Germany"}]""",
                        JsonCompareMode.STRICT));
    }

    @Test
    void theSearchKnowsIfTheNameOfACityIsRight() throws Exception {
        for (String[] name : new String[][] {{"Gdynia", "true"}, {"Gdynia, Poland", "true"}, {"Milano", "false"}, {"", "false"}, {"Gdynia" + " ".repeat(200), "false"}}) {
            mockMvc.perform(get("/cities/known").param("name", name[0])).andExpect(status().isOk()).andExpect(content().string(name[1]));
        }
        mockMvc.perform(get("/cities/known")).andExpect(status().isBadRequest());
    }

    @Test
    void anEmptyListOfACityOffersItsCountry() throws Exception {
        assertThat(empty("cities=2954172&levels=MID&days=7")).isEqualTo("No jobs in Augsburg with these filters today. See the jobs in all of Germany"
                + " -> /?where=COUNTRIES&countries=DE&levels=MID&days=7");
        assertThat(empty("cities=2954172,Berlin")).startsWith("No jobs in Augsburg or Berlin with these filters today. See the jobs in all of Germany ->");
        assertThat(empty("cities=Delft")).contains("in all of the Netherlands ->");
        assertThat(empty("cities=2954172,Berlin,Milan")).isEqualTo("No jobs in these cities with these filters today. See the jobs in their whole countries"
                + " -> /?where=COUNTRIES&countries=DE,IT");
    }

    /** The only jobs there are don't say the city: the visitor still found none in it. */
    @Test
    void theCountryIsOfferedAlsoOverTheJobsThatDoNotSayTheCity() throws Exception {
        in("DE", save(1, "Java Developer", "2026-12-01T10:00:00Z"));
        for (String more : List.of("", "&more=true")) {
            assertThat(empty("cities=2954172" + more)).startsWith("No jobs in Augsburg with these filters today.").endsWith("countries=DE" + more);
        }
        mockMvc.perform(get("/?where=CITIES&cities=2954172&more=true")).andExpect(content().string(stringContainsInOrder("See the jobs in all of",
                "These jobs don't say", "the city", "Java Developer")));

        in("DE", save(2, "Go Developer", "2026-12-01T10:00:00Z"), "Augsburg");
        mockMvc.perform(get("/?where=CITIES&cities=2954172&more=true")).andExpect(content().string(not(containsString("See the jobs in"))));
    }

    /** The text of the empty list and where its link goes. */
    private String empty(String filters) throws Exception {
        Element empty = Jsoup.parse(mockMvc.perform(get("/?where=CITIES&" + filters)).andReturn().getResponse().getContentAsString()).selectFirst(".empty");
        return empty.text() + " -> " + empty.selectFirst("a").attr("href");
    }

    private void in(String country, MadeUpAd ad, String... cities) {
        siteCopy.receive(ad.read(new Facts(true, List.of(country), List.of(cities), null, null, List.of(), null, WorkMode.HYBRID, null, List.of(), Map.of()), NOW));
    }

    private MadeUpAd save(long id, String title, String publishedAt) {
        return MadeUpAd.of(id, title, Instant.parse(publishedAt)).arrivesIn(siteCopy);
    }

    private void analyzed(MadeUpAd ad) {
        analyzed(ad, "Kotlin");
    }

    private void analyzed(MadeUpAd ad, String... techStack) {
        analyzed(ad, null, techStack);
    }

    private void analyzed(MadeUpAd ad, Seniority level, String... techStack) {
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), 2, level, List.of(), null, null, null,
                List.of(techStack), Map.of(Fact.MIN_YEARS, new Origin(Origin.Source.STATED, "2+ years"))), NOW));
    }
}
