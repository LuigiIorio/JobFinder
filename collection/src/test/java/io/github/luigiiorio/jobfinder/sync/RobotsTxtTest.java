package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class RobotsTxtTest {

    /** The one of every company on Teamtailor (29 December 2026), without the part about the programs that train an AI. */
    @Test
    void teamtailorLetsUsReadTheJobs() {
        RobotsTxt robots = RobotsTxt.of("""
                # Content signals
                User-agent: *
                Content-Signal: search=yes, ai-train=no, ai-input=yes
                Disallow: /app/
                Disallow: /jobs/internal/

                User-agent: SomeBot
                Disallow: /

                Sitemap: https://acme.teamtailor.com/sitemap.xml
                """);

        assertThat(robots.allows("/sitemap.xml")).isTrue();
        assertThat(robots.allows("/jobs/123-java-developer")).isTrue();
        assertThat(robots.allows("/jobs/internal/123")).isFalse();
        assertThat(robots.allows("/app/login")).isFalse();
    }

    @Test
    void aSiteCanForbidEverything() {
        assertThat(RobotsTxt.of("User-agent: *\nDisallow: /").allows("/jobs/1")).isFalse();
    }

    @Test
    void ourOwnRulesReplaceTheOnesForEverybody() {
        RobotsTxt robots = RobotsTxt.of("User-Agent: *\nDisallow:\n\nuser-agent: jobfinder\nuser-agent: OtherBot\ndisallow: /jobs");

        assertThat(robots.allows("/jobs/1")).isFalse();
        assertThat(robots.allows("/sitemap.xml")).isTrue();
        assertThat(RobotsTxt.of("User-agent: *\nDisallow: /\nUser-agent: JobFinder\nDisallow:").allows("/jobs/1")).isTrue();
    }

    @Test
    void theLongestRuleWins() {
        RobotsTxt robots = RobotsTxt.of("User-agent: *\nAllow: /jobs/\nDisallow: /\nDisallow: /jobs/*/apply$\nDisallow: /*?page=");

        assertThat(robots.allows("/jobs/1")).isTrue();
        assertThat(robots.allows("/jobs/1/apply")).isFalse();
        assertThat(robots.allows("/jobs/1/apply/now")).isTrue();
        assertThat(robots.allows("/people")).isFalse();
        assertThat(RobotsTxt.of("User-agent: *\nDisallow: /jobs\nAllow: /jobs").allows("/jobs")).isTrue();
    }

    @Test
    void theStarsAreAnything() {
        RobotsTxt robots = RobotsTxt.of("User-agent: *\nDisallow: /a*b*c$\nDisallow: *.pdf\nDisallow: /x/$\nDisallow: /y/*");

        assertThat(robots.allows("/a-b-c")).isFalse();
        assertThat(robots.allows("/abcbc")).isFalse();
        assertThat(robots.allows("/a-b-c-d")).isTrue();
        assertThat(robots.allows("/a-c")).isTrue();
        assertThat(robots.allows("/files/one.pdf?download")).isFalse();
        assertThat(robots.allows("/x/")).isFalse();
        assertThat(robots.allows("/x/1")).isTrue();
        assertThat(robots.allows("/y/1")).isFalse();
    }

    /** With a regular expression this rule took 12 seconds for one address, and one more star much longer. */
    @Test
    void aRuleWithManyStarsIsNotSlow() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThat(
                RobotsTxt.of("User-agent: *\nDisallow: /" + "*a".repeat(40) + "*b").allows("/" + "a".repeat(2_000))).isTrue());
    }

    @Test
    void withoutRulesEverythingIsAllowed() {
        assertThat(RobotsTxt.of("").allows("/jobs/1")).isTrue();
        assertThat(RobotsTxt.of("<html>Not found</html>").allows("/jobs/1")).isTrue();
    }
}
