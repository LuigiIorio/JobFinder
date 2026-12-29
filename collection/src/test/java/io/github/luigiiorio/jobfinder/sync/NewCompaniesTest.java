package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import io.github.luigiiorio.jobfinder.sync.NewCompanies.Ad;
import io.github.luigiiorio.jobfinder.sync.NewCompanies.Found;
import org.junit.jupiter.api.Test;

class NewCompaniesTest {

    private static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

    @Test
    void aClearCompanyIsAddedWithItsNumbers() {
        NewCompanies companies = sorted(company("acme", "Acme", ad("Backend Engineer"), ad("Backend Engineer Talent Pool"), ad("Accountant")));

        assertThat(companies.doubtful()).isEmpty();
        assertThat(companies.title()).isEqualTo("Add 1 new company, with 1 ad for a developer");
        assertThat(companies.summary()).contains("1 ad for a developer, and 3 of any kind", "| ASHBY | 1 | 1 | 1 | 3 |")
                .doesNotContain("To decide", "Not looked at");
    }

    @Test
    void theDoubtfulOnesStayOutAndAreListed() {
        NewCompanies companies = sorted(company("acme", "Acme", ad("Backend Engineer")),
                company("best-recruiting", "Best", ad("Accountant")),
                company("lends", "Lends", new Ad("Java Developer", "Berlin", null, "https://a.b/1", null, "Our client is a bank")),
                new Found(CompanyAddress.of(AtsType.ASHBY, "somewhere"), "Somewhere", List.of(ad("Cook")), false),
                company("known", "Known GmbH", ad("Cook")), company("known-events", "Known Events", ad("Cook")));

        assertThat(companies.toAdd()).extracting(Found::name).containsExactly("Acme");
        assertThat(companies.doubtful()).extracting(doubt -> doubt.company().name() + ": " + doubt.doubts()).containsExactly(
                "Lends: [it may hire for others (1 ads)]", // the only one with a job for a developer
                "Best: [name of an agency or of a test]",
                "Known GmbH: [same name as Known, already here]",
                "Known Events: [maybe another page of Known, already here]",
                "Somewhere: [place not sure]");
        assertThat(companies.summary()).contains("5 doubtful companies", "| ASHBY,lends | Lends |");
        assertThat(companies.migration(MONDAY, FindCompanies.SOURCES)).doesNotContain("lends");
    }

    @Test
    void theSameNameTwiceIsADoubtForBoth() {
        NewCompanies companies = sorted(company("acme", "Acme", ad("Cook")), company("acme-gmbh", "Acme GmbH", ad("Cook")));

        assertThat(companies.toAdd()).isEmpty();
        assertThat(companies.doubtful()).hasSize(2);
    }

    @Test
    void whoIsDecidedByHandIsNotADoubtAnyMore() {
        Found company = company("best-recruiting", "Best", ad("Cook"));

        assertThat(NewCompanies.of(List.of(company), List.of(), Set.of(company.address()), List.of()).toAdd()).containsExactly(company);
    }

    @Test
    void theMigrationTakesTheNextNumber() {
        assertThat(NewCompanies.migrationName(Stream.of("V2__a.sql", "V10__b.sql", "V9__c.sql", "R__d.sql"), MONDAY))
                .isEqualTo("V11__add_companies_found_on_2027_01_04.sql");
    }

    /** The names are written by the companies: whatever they write, the next run must read the same companies from the migration. */
    @Test
    void namesCannotBreakTheMigration() {
        NewCompanies companies = sorted(company("obrien", "O'Brien", ad("Cook")), company("lines", "Two\nlines ${flyway}", ad("Cook")));

        String migration = companies.migration(MONDAY, FindCompanies.SOURCES);

        assertThat(migration).doesNotContain("${").endsWith("');\n");
        assertThat(FindCompanies.inserted(migration)).isEqualTo(Map.of(CompanyAddress.of(AtsType.ASHBY, "obrien"), "O'Brien",
                CompanyAddress.of(AtsType.ASHBY, "lines"), "Two lines $ {flyway}"));
    }

    @Test
    void whatOthersWriteIsOnlyTextInThePullRequest() {
        Ad ad = new Ad("Developer | @luigi [click](https://evil.example) <img src=x>", "Berlin", null, "https://a.b/1) [x](https://evil.example", null, "");

        String summary = sorted(company("acme", "Acme @team", ad)).summary();

        assertThat(summary).doesNotContain("@luigi", "@team", "<img", "[click](", "[x](").contains("Developer \\| @\u200Bluigi");
    }

    @Test
    void nothingBecomesALinkOrClosesSomething() {
        assertThat(NewCompanies.text("fixes GH-1, #2, see https://evil.example or www.evil.example"))
                .doesNotContain("GH-1", "#2", "://e", "www.e").contains("evil.example");
    }

    /** The cut at 100 letters can fall in the middle of an emoji, and a job board can send half of one. */
    @Test
    void anEmojiCannotStopTheSearch() {
        String name = "a".repeat(99) + "\uD83D\uDE80 rocket";

        assertThat(NewCompanies.clean(name)).isEqualTo("a".repeat(99) + "\uD83D\uDE80");
        assertThat(NewCompanies.clean("half \uD83D of it")).isEqualTo("half   of it");
    }

    @Test
    void theReadmeSaysHowManyCompaniesThereAre() {
        String readme = "**2,000+** companies checked twice a day, **100,000+** ads. The pages of 2,000+ companies. It took 7 minutes.";

        Locale ofThisComputer = Locale.getDefault();
        Locale.setDefault(Locale.ITALY); // it writes 2.300
        try {
            assertThat(NewCompanies.readme(readme, 2_399))
                    .isEqualTo("**2,300+** companies checked twice a day, **100,000+** ads. The pages of 2,300+ companies. It took 7 minutes.");
        } finally {
            Locale.setDefault(ofThisComputer);
        }
        assertThat(NewCompanies.saysHowManyCompanies("Many companies")).isFalse();
    }

    /** GitHub refuses a longer text, and then there would be no pull request at all. */
    @Test
    void thousandsOfCompaniesStillFitInThePullRequest() {
        Ad ad = new Ad("Backend Engineer ".repeat(20), "Berlin", null, "https://jobs.ashbyhq.com/" + "a".repeat(80), null, "");
        List<Found> many = IntStream.range(0, 2_000).mapToObj(i -> company("recruit".repeat(i % 2) + i, "Company " + i, ad)).toList();

        String summary = NewCompanies.of(many, List.of(), Set.of(), List.of()).summary();

        assertThat(summary).containsPattern("And \\d+ more").hasSizeLessThan(60_000);
    }

    @Test
    void whatCouldNotBeLookedAtIsSaid() {
        assertThat(NewCompanies.of(List.of(company("acme", "Acme", ad("Cook"))), List.of(), Set.of(), List.of("LEVER stopped answering")).summary())
                .contains("Not looked at", "- LEVER stopped answering");
    }

    private static NewCompanies sorted(Found... companies) {
        return NewCompanies.of(List.of(companies), List.of("Known"), Set.of(), List.of());
    }

    private static Found company(String slug, String name, Ad... ads) {
        return new Found(CompanyAddress.of(AtsType.ASHBY, slug), name, List.of(ads), true);
    }

    private static Ad ad(String title) {
        return new Ad(title, "Berlin", null, "https://jobs.ashbyhq.com/acme/1", null, "You work with us");
    }
}
