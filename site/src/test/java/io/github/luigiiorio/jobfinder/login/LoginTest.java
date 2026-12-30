package io.github.luigiiorio.jobfinder.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobService;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.MadeUpAd;
import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.analysis.AnalysisRepository;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.login.FakeProviders.Person;
import io.github.luigiiorio.jobfinder.message.SiteCopy;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The whole login, from the click to the saved job, with a real PostgreSQL and a fake Google and GitHub. */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import({TestcontainersConfiguration.class, LoginTest.Fakes.class})
class LoginTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Fakes {

        @Bean
        FakeProviders fakeProviders() {
            return new FakeProviders(0);
        }

        @Bean
        @Primary
        LoginProviders testLoginProviders(FakeProviders fakes) {
            return fakes.registrations();
        }
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    FakeProviders fakes;
    @Autowired
    JdbcClient database;
    @Autowired
    AnalysisRepository analysisRepository;
    @Autowired
    JobPostingRepository jobPostingRepository;
    @Autowired
    SiteCopy siteCopy;
    @Autowired
    SavedJobService savedJobs;

    @BeforeEach
    void emptyDatabase() {
        database.sql("truncate account, account_identity, saved_job, spring_session, spring_session_attributes").update();
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();
    }

    @Test
    void theSameVerifiedEmailOnGoogleAndGitHubIsTheSameAccount() throws Exception {
        login("google", FakeProviders.ANNA);
        login("github", FakeProviders.ANNA); // there her email has capital letters
        login("github", FakeProviders.ANNA);
        assertThat(count("account")).isEqualTo(1);
        assertThat(count("account_identity")).isEqualTo(2);

        login("google", FakeProviders.MARCO);
        login("github", FakeProviders.MARCO); // another main email
        assertThat(count("account")).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"google", "github"})
    void anEmailThatIsNotVerifiedOpensNothing(String provider) throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/" + provider)).andReturn();
        mockMvc.perform(back(provider, FakeProviders.NOT_VERIFIED, start)).andExpect(redirectedUrl("/login?problem=email"));

        assertThat(count("account")).isZero();
        mockMvc.perform(get("/login?problem=email")).andExpect(content().string(containsString("not verified")));
    }

    @Test
    void whoCancelsGoesOnWithoutALogin() throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/google")).andReturn();
        mockMvc.perform(get("/login/oauth2/code/google").param("error", "access_denied").param("state", asked(start).get("state"))
                .cookie(session(start))).andExpect(redirectedUrl("/login?problem=cancelled"));
        mockMvc.perform(get("/")).andExpect(status().isOk());
    }

    /** The ad or the city that the visitor was looking at. The filters in the address stay out: after the login the ones of the account count. */
    @ParameterizedTest
    @CsvSource({"/postings/7, /postings/7", "/jobs/berlin, /jobs/berlin", "/jobs/berlin?from=here, /jobs/berlin", "/jobs, /jobs",
            "/?where=CITIES&cities=Rome&job=7, /?job=7", "/?job=7&days=1, /?job=7", "/?where=CITIES&cities=Rome, /", "/, /", "/feedback, /",
            "/postings/99999999999999999999, /", "//example.com/jobs/berlin, /"})
    void afterTheLoginTheVisitorIsBackWhereTheyWere(String before, String after) throws Exception {
        MockHttpServletRequestBuilder click = get("/login").header("Referer", "https://jobfinderfordevs.com" + before);
        MvcResult page = mockMvc.perform(click).andExpect(status().isOk()).andReturn();
        Cookie[] others = page.getResponse().getCookie("SESSION") == null ? new Cookie[0] : new Cookie[]{session(page)};
        assertThat(others.length).isEqualTo(after.equals("/") ? 0 : 1);

        MvcResult start = mockMvc.perform(others.length == 0 ? get("/oauth2/authorization/github") : get("/oauth2/authorization/github").cookie(others)).andReturn();
        mockMvc.perform(back("github", FakeProviders.ANNA, start, others)).andExpect(redirectedUrl(after));
    }

    /** The page of before stays after a login that did not work, and goes away when "Log in" is clicked on another one. */
    @Test
    void thePageBeforeTheLoginIsTheLastOne() throws Exception {
        Cookie visitor = session(mockMvc.perform(get("/login").header("Referer", "https://jobfinderfordevs.com/postings/7")).andReturn());
        mockMvc.perform(get("/login?problem=cancelled").header("Referer", "https://accounts.google.com/").cookie(visitor));
        mockMvc.perform(get("/login").header("Referer", "https://jobfinderfordevs.com/login?problem=cancelled").cookie(visitor));
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/github").cookie(visitor)).andReturn();
        mockMvc.perform(back("github", FakeProviders.ANNA, start, visitor)).andExpect(redirectedUrl("/postings/7"));

        Cookie another = session(mockMvc.perform(get("/login").header("Referer", "https://jobfinderfordevs.com/postings/7")).andReturn());
        mockMvc.perform(get("/login").header("Referer", "https://jobfinderfordevs.com/").cookie(another));
        start = mockMvc.perform(get("/oauth2/authorization/github").cookie(another)).andReturn();
        mockMvc.perform(back("github", FakeProviders.ANNA, start, another)).andExpect(redirectedUrl("/"));
    }

    /** The answer of a login that this browser never started: somebody could log me in to their account. */
    @Test
    void aLoginStartedInAnotherBrowserIsRefused() throws Exception {
        MvcResult theirs = mockMvc.perform(get("/oauth2/authorization/github")).andReturn();
        mockMvc.perform(get("/login/oauth2/code/github").param("code", fakes.codeOf(FakeProviders.MARCO, null))
                .param("state", asked(theirs).get("state"))).andExpect(redirectedUrl("/login?problem=failed"));
        assertThat(count("account")).isZero();
    }

    /** Nobody can log in until I change the keys, and trying again does not help: the ERROR sends me an email. */
    @ParameterizedTest
    @ValueSource(strings = {"google", "github"})
    void whenOurKeysAreRefusedIKnowIt(String provider, CapturedOutput output) throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/" + provider)).andReturn();
        fakes.keysExpired(true);
        try {
            mockMvc.perform(back(provider, FakeProviders.ANNA, start)).andExpect(redirectedUrl("/login?problem=failed"));
        } finally {
            fakes.keysExpired(false);
        }
        assertThat(output).containsPattern(" ERROR .*Login failed: invalid_token_response");
    }

    /** The bots open the address where Google and GitHub send back, and a visitor can go back to an old one: nothing is broken. */
    @Test
    void aLoginThatNobodyStartedIsNotAnError(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/login/oauth2/code/github")).andExpect(redirectedUrl("/login?problem=failed"));
        mockMvc.perform(get("/login/oauth2/code/github?code=x&state=y")).andExpect(redirectedUrl("/login?problem=failed"));
        assertThat(output).contains("Login failed: invalid_request", "Login failed: authorization_request_not_found").doesNotContain(" ERROR ");
    }

    /** One in each tab: the first one works, also if it is not the last one started. */
    @Test
    void twoLoginsCanStartTogether() throws Exception {
        MvcResult first = mockMvc.perform(get("/oauth2/authorization/google")).andReturn();
        MvcResult second = mockMvc.perform(get("/oauth2/authorization/github").cookie(session(first))).andReturn();

        mockMvc.perform(back("google", FakeProviders.ANNA, first)).andExpect(redirectedUrl("/"));
        assertThat(count("account")).isEqualTo(1);
        assertThat(asked(second)).containsKey("state");
    }

    @Test
    void aNameWithAStrangeCharacterDoesNotStopTheLogin() throws Exception {
        login("google", FakeProviders.STRANGE);
        assertThat(database.sql("select name from account").query(String.class).single()).isEqualTo("Anna Strange");
    }

    /** "Hide all" and "Undo" on the same jobs in another order, all together: before, some of them stopped each other. */
    @Test
    void clicksAtTheSameMomentAllWork() throws Exception {
        List<String> ids = IntStream.rangeClosed(1, 30).mapToObj(i -> job("" + i, "Developer " + i).toString()).toList();
        Cookie anna = login("google", FakeProviders.ANNA);
        RequestPostProcessor token = tokenOfThePage();
        try (ExecutorService clicks = Executors.newFixedThreadPool(8)) {
            List<Future<Integer>> answers = IntStream.range(0, 40).mapToObj(i -> clicks.submit(() -> mockMvc.perform(
                    post(i % 4 == 3 ? "/postings/show-all" : "/postings/hide-all").param("id", (i % 2 == 0 ? ids : ids.reversed()).toArray(String[]::new))
                            .cookie(anna).with(token)).andReturn().getResponse().getStatus())).toList();
            for (Future<Integer> answer : answers) {
                assertThat(answer.get()).isEqualTo(302);
            }
        }
    }

    /** The account is deleted in another tab while a click is on its way. */
    @Test
    void aClickOfADeletedAccountSavesNothing() throws Exception {
        Long id = job("1", "Java Developer");
        login("google", FakeProviders.ANNA);
        Long account = database.sql("select id from account").query(Long.class).single();
        database.sql("delete from account").update();

        savedJobs.mark(account, List.of(id), SavedJobStatus.HIDDEN, Instant.now());
        assertThat(count("saved_job")).isZero();
    }

    /** The page was open for too long: the filters of its tab stay. */
    @Test
    void afterAPageTooOldTheFiltersOfTheTabStay() throws Exception {
        mockMvc.perform(post("/postings/1/mark").param("where", "CITIES").param("cities", "The Hague").param("levels", "MID", "SENIOR"))
                .andExpect(redirectedUrl("/?expired&where=CITIES&cities=The%20Hague&levels=MID%2CSENIOR"));
    }

    /** After Undo without any job in the request, sent by hand. */
    @Test
    void undoOfNothingIsAWrongRequest() throws Exception {
        mockMvc.perform(post("/postings/show-all").param("id", "").cookie(login("google", FakeProviders.ANNA)).with(tokenOfThePage()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void whoOnlyReadsHasNoSessionInTheDatabase() throws Exception {
        for (String page : List.of("/", "/login", "/privacy", "/how-jobfinder-works")) {
            mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(cookie().doesNotExist("SESSION"));
        }
        mockMvc.perform(post("/filters").with(tokenOfThePage())).andExpect(cookie().doesNotExist("SESSION"));
        assertThat(count("spring_session")).isZero();
    }

    @Test
    void theJobHiddenBeforeTheLoginIsMarkedAfterIt() throws Exception {
        Long id = job("1", "Java Developer");
        MvcResult click = mockMvc.perform(post("/postings/{id}/mark", id).param("status", "HIDDEN").param("from", "LIST").param("days", "7").param("page", "3").with(tokenOfThePage()))
                .andExpect(redirectedUrl("/login")).andReturn();
        mockMvc.perform(get("/login").cookie(session(click)))
                .andExpect(content().string(stringContainsInOrder("Java Developer", "hidden", "Continue with", "Google", "GitHub")));

        MvcResult start = mockMvc.perform(get("/oauth2/authorization/github").cookie(session(click))).andReturn();
        MvcResult done = mockMvc.perform(back("github", FakeProviders.ANNA, start, session(click)))
                .andExpect(redirectedUrl("/?days=7&page=3&marked=" + id)).andReturn();

        assertThat(session(done).getValue()).isNotEqualTo(session(click).getValue()); // nobody can prepare a session for me
        assertThat(database.sql("select status from saved_job where job_posting_id = ?").param(id).query(String.class).single()).isEqualTo("HIDDEN");
        mockMvc.perform(get("/?marked=" + id).cookie(session(done))).andExpect(content().string(
                stringContainsInOrder("My jobs", "Account", "<strong>0</strong>", "just-marked", "Java Developer", "Hidden.", "Undo")));
        mockMvc.perform(get("/").cookie(session(done))).andExpect(content().string(not(containsString("Java Developer"))));
    }

    @Test
    void withoutALoginApplyIsOnlyALinkToTheAd() throws Exception {
        Long id = job("1", "Java Developer");
        job("2", "Go Developer");
        for (String page : List.of("/?job=" + id, "/postings/" + id)) {
            String html = mockMvc.perform(get(page)).andExpect(content().string(stringContainsInOrder("href=\"/postings/" + id + "/original\"", ">Apply</a>",
                            ">Hide</summary>", "To hide a job you need to log in", ">Log in and hide it</button>")))
                    .andExpect(content().string(not(containsString("data-ad")))).andExpect(content().string(not(containsString("Original ad"))))
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).containsOnlyOnce("href=\"/login\"").containsOnlyOnce(">Apply</a>");
        }

        // The login ended while the page was open: the ad opens anyway
        mockMvc.perform(post("/postings/{id}/apply", id).with(tokenOfThePage())).andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("https://example.com/1")).andExpect(cookie().doesNotExist("SESSION"));
        assertThat(count("saved_job")).isZero();
    }

    @Test
    void withALoginApplyOpensTheAdAndMarksTheJob() throws Exception {
        Long id = job("1", "Java Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(stringContainsInOrder("Original ad", "data-ad=\"/postings/" + id + "/original\"",
                "formaction=\"/postings/" + id + "/apply\"", ">Apply</button>")));

        mockMvc.perform(post("/postings/{id}/apply", id).cookie(anna).with(tokenOfThePage())).andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("https://example.com/1"));
        assertThat(database.sql("select status from saved_job").query(String.class).list()).containsExactly("APPLIED");
        mockMvc.perform(get("/?marked=" + id).cookie(anna)).andExpect(content().string(
                stringContainsInOrder("Java Developer", "Marked as applied. Did not apply?", "Undo")));
    }

    @Test
    void aClosedJobHasNoApply() throws Exception {
        Long id = job("1", "Java Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        mark(id, "HIDDEN", anna);
        database.sql("update job_posting set closed_at = now()").update();
        mockMvc.perform(get("/my-jobs").cookie(anna)).andExpect(content().string(stringContainsInOrder("Java Developer", "No longer on the company site", "Undo")))
                .andExpect(content().string(not(containsString(">Apply<"))));
    }

    @Test
    void aMarkedJobLeavesTheListAndUndoBringsItBack() throws Exception {
        Long id = job("1", "Java Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        Cookie marco = login("google", FakeProviders.MARCO);

        mark(id, "HIDDEN", anna);
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(not(containsString("Java Developer"))));
        mockMvc.perform(get("/").cookie(marco)).andExpect(content().string(containsString("Java Developer")));
        mockMvc.perform(get("/my-jobs").cookie(anna)).andExpect(content().string(stringContainsInOrder("Applied", "Hidden", "Java Developer", "N26", "Apply", "Undo")));

        mark(id, "APPLIED", anna); // from the page of the hidden jobs
        mark(id, "HIDDEN", anna); // an application is never lost with one click
        assertThat(database.sql("select status from saved_job").query(String.class).list()).containsExactly("APPLIED");
        mockMvc.perform(get("/postings/{id}", id).cookie(anna)).andExpect(content().string(stringContainsInOrder("Marked as applied", "Did not apply?", "Undo")))
                .andExpect(content().string(not(containsString(">Hide<"))));

        mockMvc.perform(post("/postings/{id}/unmark", id).param("from", "MY_JOBS").cookie(anna).with(tokenOfThePage())).andExpect(redirectedUrl("/my-jobs"));
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(containsString("Java Developer")));
    }

    /** One card, and every place has its own buttons. */
    @Test
    void aMarkOnAJobWithManyPlacesIsOnlyForOnePlace() throws Exception {
        Long first = job("1", "Java Developer");
        Long second = job("2", "Java Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(stringContainsInOrder("<strong>1</strong>", "2 places", "choose one of", "Hide", "Hide")));

        mark(first, "HIDDEN", anna);

        String after = mockMvc.perform(get("/").param("marked", "" + first).cookie(anna)).andReturn().getResponse().getContentAsString();
        assertThat(after).contains("<strong>1</strong>", "class=\"places\" open", "Hidden.", "Undo", "/postings/" + second + "/mark").doesNotContain("/postings/" + first + "/mark");
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(containsString("/postings/" + second + "/mark")))
                .andExpect(content().string(not(containsString("/postings/" + first + "/")))).andExpect(content().string(not(containsString("2 places"))));
    }

    /** All the places with one click, and all back. A place that became an application in the meantime is not touched. */
    @Test
    void hideAllHidesEveryPlaceAndUndoBringsThemBack() throws Exception {
        Long first = job("1", "Java Developer");
        Long second = job("2", "Java Developer");
        job("3", "Go Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        mockMvc.perform(get("/?job=" + first).cookie(anna)).andExpect(content().string(stringContainsInOrder("action=\"/postings/hide-all\"", ">Hide all</button>")));

        mockMvc.perform(post("/postings/hide-all").param("id", "" + first, "" + second).param("days", "7").param("more", "true").cookie(anna).with(tokenOfThePage()))
                .andExpect(redirectedUrl("/?days=7&more=true&marked=" + first + "," + second));
        mockMvc.perform(get("/?marked=" + first + "," + second).cookie(anna)).andExpect(content().string(stringContainsInOrder("<strong>1</strong>",
                "Java Developer", "Hidden in 2 places.", "/postings/show-all", "Undo", "Go Developer</h2>")));
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(not(containsString("Java Developer"))));

        mark(second, "APPLIED", anna);
        mockMvc.perform(post("/postings/show-all").param("id", "" + first, "" + second).cookie(anna).with(tokenOfThePage())).andExpect(redirectedUrl("/?job=" + first));
        assertThat(database.sql("select status from saved_job").query(String.class).list()).containsExactly("APPLIED");

        mockMvc.perform(post("/postings/hide-all").param("id", "999").cookie(anna).with(tokenOfThePage())).andExpect(status().isNotFound());
    }

    @Test
    void hideAllBeforeTheLoginHidesEveryPlaceAfterIt() throws Exception {
        Long first = job("1", "Java Developer");
        Long second = job("2", "Java Developer");
        mockMvc.perform(get("/")).andExpect(content().string(stringContainsInOrder(">Hide all</summary>", "Log in and hide all")));
        MvcResult click = mockMvc.perform(post("/postings/hide-all").param("id", "" + first, "" + second).with(tokenOfThePage()))
                .andExpect(redirectedUrl("/login")).andReturn();
        mockMvc.perform(get("/login").cookie(session(click))).andExpect(content().string(stringContainsInOrder("Java Developer", "hidden", "2", "places")));

        MvcResult start = mockMvc.perform(get("/oauth2/authorization/github").cookie(session(click))).andReturn();
        mockMvc.perform(back("github", FakeProviders.ANNA, start, session(click))).andExpect(redirectedUrl("/?marked=" + first + "," + second));
        assertThat(database.sql("select status from saved_job").query(String.class).list()).containsExactly("HIDDEN", "HIDDEN");
    }

    /** Who logged in knows what the site does. */
    @Test
    void withALoginThePageStartsWithTheFilters() throws Exception {
        mockMvc.perform(get("/")).andExpect(content().string(containsString("Spend your time applying")));
        mockMvc.perform(get("/").cookie(login("google", FakeProviders.ANNA))).andExpect(content().string(not(containsString("Spend your time applying"))))
                .andExpect(content().string(stringContainsInOrder("Developer jobs</h1>", "id=\"filters\"")));
    }

    @Test
    void aJobWithTheSameTitleStaysWithANoteOnlyAfterAnApplication() throws Exception {
        Long berlin = job("1", "Java Developer");
        Long munich = job("2", "java developer ");
        job("3", "Go Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        String note = "href=\"/postings/" + berlin + "\">similar job</a> here";

        mark(berlin, "HIDDEN", anna);
        mockMvc.perform(get("/").cookie(anna)).andExpect(content().string(not(containsString("similar job"))));

        mark(berlin, "APPLIED", anna);
        String page = mockMvc.perform(get("/?job=" + munich).cookie(anna)).andReturn().getResponse().getContentAsString();
        assertThat(page).containsOnlyOnce(note).contains("Go Developer");
        mockMvc.perform(get("/postings/{id}", munich).cookie(anna)).andExpect(content().string(containsString(note)));
    }

    /** No foreign key: the ads are only a copy. */
    @Test
    void aMarkOfAJobThatIsGoneBreaksNothing() throws Exception {
        Long id = job("1", "Java Developer");
        Cookie anna = login("google", FakeProviders.ANNA);
        mark(id, "APPLIED", anna);
        analysisRepository.deleteAll();
        jobPostingRepository.deleteAll();

        mockMvc.perform(get("/my-jobs").cookie(anna)).andExpect(status().isOk()).andExpect(content().string(not(containsString("Java Developer"))));
        mockMvc.perform(get("/").cookie(anna)).andExpect(status().isOk());
        mockMvc.perform(post("/postings/{id}/mark", id).param("status", "APPLIED").param("from", "LIST").cookie(anna).with(tokenOfThePage()))
                .andExpect(status().isNotFound());
    }

    @Test
    void theFirstLoginCopiesTheFiltersOfTheBrowserAndThenTheAccountWins() throws Exception {
        Cookie italy = browserFilters("IT");
        Cookie spain = browserFilters("ES");

        Cookie anna = login("google", FakeProviders.ANNA, italy);
        mockMvc.perform(get("/").cookie(anna, italy)).andExpect(content().string(containsString(">Italy</span></summary>")));
        Cookie phone = login("github", FakeProviders.ANNA, spain);
        mockMvc.perform(get("/").cookie(phone, spain)).andExpect(content().string(containsString(">Italy</span></summary>")));

        mockMvc.perform(post("/filters").param("where", "COUNTRIES").param("countries", "FR").cookie(phone).with(tokenOfThePage()))
                .andExpect(cookie().doesNotExist("filters"));
        mockMvc.perform(get("/").cookie(anna, italy)).andExpect(content().string(containsString(">France</span></summary>")));
        mockMvc.perform(get("/").cookie(italy)).andExpect(content().string(containsString(">Italy</span></summary>"))); // after the logout
    }

    @ParameterizedTest
    @ValueSource(strings = {"/filters", "/logout", "/account/delete", "/postings/1/mark?status=APPLIED&from=LIST", "/postings/1/apply", "/postings/1/unmark?from=LIST"})
    void withoutTheTokenOfThePageNothingIsSaved(String action) throws Exception {
        Cookie anna = login("google", FakeProviders.ANNA);
        mockMvc.perform(post(action).cookie(anna)).andExpect(redirectedUrl("/?expired")).andExpect(cookie().doesNotExist("filters"));
        mockMvc.perform(post(action).cookie(anna).param("_csrf", "made-up")).andExpect(redirectedUrl("/?expired"));

        assertThat(count("account")).isEqualTo(1);
        mockMvc.perform(get("/account").cookie(anna)).andExpect(status().isOk());
    }

    @Test
    void theAccountPageAsksForALogin() throws Exception {
        for (String page : List.of("/account", "/my-jobs")) {
            mockMvc.perform(get(page)).andExpect(redirectedUrl("/login"));
        }
        mockMvc.perform(get("/account").cookie(login("github", FakeProviders.ANNA)))
                .andExpect(content().string(stringContainsInOrder("anna-test", "anna@example.com", "GitHub", "Log out", "Delete my account")));
    }

    /** A user of the site is not the administrator. */
    @ParameterizedTest
    @ValueSource(strings = {"/sync", "/analysis?limit=0", "/a-command-nobody-opened"})
    void aLoginDoesNotOpenTheCommands(String command) throws Exception {
        mockMvc.perform(post(command).cookie(login("google", FakeProviders.ANNA)).with(tokenOfThePage())).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingTheAccountDeletesEverythingAndLogsOutEveryDevice() throws Exception {
        Long id = job("1", "Java Developer");
        Cookie computer = login("google", FakeProviders.ANNA);
        Cookie phone = login("github", FakeProviders.ANNA);
        Cookie marco = login("google", FakeProviders.MARCO);
        mark(id, "APPLIED", computer);
        mark(id, "APPLIED", marco);

        mockMvc.perform(post("/account/delete").cookie(computer).with(tokenOfThePage())).andExpect(redirectedUrl("/privacy?deleted"));

        assertThat(count("account")).isEqualTo(1);
        assertThat(count("account_identity")).isEqualTo(1);
        assertThat(count("saved_job")).isEqualTo(1);
        assertThat(count("spring_session")).isEqualTo(1);
        mockMvc.perform(get("/account").cookie(phone)).andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/account").cookie(marco)).andExpect(status().isOk());
    }

    @Test
    void theLogoutClosesTheSession() throws Exception {
        Cookie anna = login("google", FakeProviders.ANNA);
        mockMvc.perform(post("/logout").cookie(anna).with(tokenOfThePage())).andExpect(redirectedUrl("/"));
        mockMvc.perform(get("/account").cookie(anna)).andExpect(redirectedUrl("/login"));
        assertThat(count("spring_session")).isZero();
        // The second click of a double click: the token of the page is gone, but there is nothing to warn about
        mockMvc.perform(post("/logout").cookie(anna)).andExpect(redirectedUrl("/"));
    }

    /** What Google and GitHub say is used and thrown away. */
    @Test
    void theSessionLasts30DaysAndKnowsOnlyTheAccount() throws Exception {
        login("google", FakeProviders.ANNA);
        assertThat(database.sql("select max_inactive_interval from spring_session").query(Integer.class).single()).isEqualTo(30 * 24 * 3600);
        assertThat(database.sql("select attribute_name from spring_session_attributes").query(String.class).list())
                .allSatisfy(name -> assertThat(name).matches("accountId|.*PRINCIPAL_NAME_INDEX_NAME"));
    }

    /** After an update of the libraries, for example. */
    @Test
    void aSessionThatCannotBeReadIsALoginToDoAgain() throws Exception {
        Cookie anna = login("google", FakeProviders.ANNA);
        database.sql("update spring_session_attributes set attribute_bytes = 'broken'").update();
        mockMvc.perform(get("/").cookie(anna)).andExpect(status().isOk()).andExpect(content().string(containsString("Log in")));
    }

    /** The real token, taken from a page like a browser does: csrf() of Spring would put another mechanism in its place. */
    private RequestPostProcessor tokenOfThePage() throws Exception {
        MockHttpServletResponse page = mockMvc.perform(get("/")).andReturn().getResponse();
        Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(page.getContentAsString());
        assertThat(token.find()).isTrue();
        Cookie proof = page.getCookie("XSRF-TOKEN");
        return request -> {
            request.addParameter("_csrf", token.group(1));
            Cookie[] others = request.getCookies() == null ? new Cookie[0] : request.getCookies();
            request.setCookies(Stream.concat(Stream.of(others), Stream.of(proof)).toArray(Cookie[]::new));
            return request;
        };
    }

    private Cookie login(String provider, Person person, Cookie... others) throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/" + provider)).andReturn();
        return session(mockMvc.perform(back(provider, person, start, others)).andExpect(status().is3xxRedirection()).andReturn());
    }

    /** The browser comes back from Google or GitHub. */
    private MockHttpServletRequestBuilder back(String provider, Person person, MvcResult start, Cookie... others) {
        MockHttpServletRequestBuilder request = get("/login/oauth2/code/" + provider)
                .param("code", fakes.codeOf(person, asked(start).get("nonce"))).param("state", asked(start).get("state"));
        for (Cookie cookie : others) {
            request.cookie(cookie);
        }
        return session(start) == null ? request : request.cookie(session(start));
    }

    private static Map<String, String> asked(MvcResult start) {
        return FakeProviders.parametersOf(start.getResponse().getRedirectedUrl());
    }

    private static Cookie session(MvcResult result) {
        return result.getResponse().getCookie("SESSION");
    }

    private void mark(Long id, String status, Cookie session) throws Exception {
        mockMvc.perform(post("/postings/{id}/mark", id).param("status", status).param("from", "LIST").cookie(session).with(tokenOfThePage()))
                .andExpect(redirectedUrl("/?marked=" + id));
    }

    private Cookie browserFilters(String country) throws Exception {
        return mockMvc.perform(post("/filters").param("where", "COUNTRIES").param("countries", country).with(tokenOfThePage()))
                .andReturn().getResponse().getCookie("filters");
    }

    private int count(String table) {
        return database.sql("select count(*) from " + table).query(Integer.class).single();
    }

    private Long job(String id, String title) {
        Instant now = Instant.now();
        MadeUpAd ad = MadeUpAd.of(Long.parseLong(id), title, now).arrivesIn(siteCopy);
        siteCopy.receive(ad.read(new Facts(true, List.of("DE"), List.of("Berlin"), null, null, List.of(), null, null, null, List.of(), Map.of()), now));
        return ad.id();
    }
}
