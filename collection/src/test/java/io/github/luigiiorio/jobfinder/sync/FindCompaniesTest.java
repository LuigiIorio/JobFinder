package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.zip.GZIPOutputStream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The search for new companies, without the network: the lists are files that look just downloaded. */
class FindCompaniesTest {

    @TempDir
    private Path folder;

    /** A new job board is in the sync on its own, but here it needs its line: without it, its companies cannot be looked at. */
    @Test
    void everyJobBoardCanBeSearched() {
        assertThat(FindCompanies.JOB_BOARDS).extracting(JobBoard::type).containsExactlyInAnyOrder(AtsType.values());
    }

    @Test
    void aPublicListGivesTheCompaniesOnOurJobBoards() throws IOException {
        Files.writeString(folder.resolve("a-list.csv"), """
                company,ats,page
                "Acme, Inc.",ashby,https://jobs.ashbyhq.com/Acme%20Inc?x=1
                Europe,lever,https://jobs.eu.lever.co/europe/1
                Only the name,greenhouse,onlyname
                Its own site,teamtailor,https://careers.Example.com/jobs
                In the host,personio,https://in-the-host.jobs.personio.de
                Not ours,smartrecruiters,https://jobs.smartrecruiters.com/NotOurs
                too short
                """);
        PublicList list = new PublicList("a list", "https://nobody.invalid",
                cells -> cells.size() < 3 ? null : new PublicList.Row(cells.get(1), cells.get(2), cells.get(0)));

        assertThat(list.companies(new FileCache(folder))).containsOnly(entry(CompanyAddress.of(AtsType.ASHBY, "acme inc"), "Acme, Inc."),
                entry(CompanyAddress.of(AtsType.LEVER_EUROPE, "europe"), "Europe"), entry(CompanyAddress.of(AtsType.GREENHOUSE, "onlyname"), "Only the name"),
                entry(CompanyAddress.of(AtsType.TEAMTAILOR, "careers.example.com"), "Its own site"), entry(CompanyAddress.of(AtsType.PERSONIO, "in-the-host"), "In the host"));
    }

    /** A small index of the web, with three addresses in each piece, long enough to be searched in many steps. */
    @Test
    void theWebIndexGivesAllTheCompaniesOfASite() throws IOException {
        List<String> web = new ArrayList<>();
        IntStream.range(0, 3_000).forEach(i -> web.add("com,ashbyhq,jobs)/company%04d/%d https://jobs.ashbyhq.com/Company%04d/%d".formatted(i / 2, i, i / 2, i)));
        IntStream.range(0, 9_000).forEach(i -> web.add("com,a%05d)/ https://a%05d.com/".formatted(i, i)));
        IntStream.range(0, 9_000).forEach(i -> web.add("com,z%05d)/ https://z%05d.com/".formatted(i, i)));
        web.addAll(List.of("com,ashbyhq,jobs)/robots.txt https://jobs.ashbyhq.com/robots.txt", "com,ashbyhq,jobs)/%zz https://jobs.ashbyhq.com/%zz",
                "com,ashbyhq,jobs)/{{slug}}/a https://jobs.ashbyhq.com/braces/{{a}}",
                "co,lever,eu,jobs)/first https://jobs.eu.lever.co/first?lever-source=a", "io,greenhouse,job-boards)/last https://job-boards.greenhouse.io/last"));
        WebIndex index = new WebIndex();

        Map<CompanyAddress, String> companies = index.companies(new SmallWeb(folder, web, "none"));

        assertThat(index.problems()).isEmpty();
        assertThat(companies).hasSize(1_503).containsKeys(CompanyAddress.of(AtsType.ASHBY, "braces"), CompanyAddress.of(AtsType.ASHBY, "company0000"), CompanyAddress.of(AtsType.ASHBY, "company1499"),
                CompanyAddress.of(AtsType.LEVER_EUROPE, "first"), CompanyAddress.of(AtsType.GREENHOUSE, "last"));
    }

    @Test
    void whatTheWebIndexDoesNotAnswerIsSaidAndTheRestGoesOn() throws IOException {
        List<String> web = List.of("com,ashbyhq,jobs)/acme https://jobs.ashbyhq.com/acme");
        WebIndex index = new WebIndex();

        assertThat(index.companies(new SmallWeb(folder, web, "CC-MAIN-2026-47"))).containsOnlyKeys(CompanyAddress.of(AtsType.ASHBY, "acme"));
        assertThat(index.problems()).isNotEmpty().allMatch(problem -> problem.contains("in CC-MAIN-2026-47"));
    }

    /** Common Crawl without the network. */
    private static class SmallWeb extends FileCache {

        private final ByteArrayOutputStream pieces = new ByteArrayOutputStream();
        private final StringBuilder index = new StringBuilder();
        private final String broken;

        SmallWeb(Path folder, List<String> web, String broken) throws IOException {
            super(folder);
            this.broken = broken;
            Files.writeString(folder.resolve("web-index.html"), "<a>CC-MAIN-2026-47</a> <a>CC-MAIN-2026-51</a>");
            List<String> inOrder = web.stream().sorted().toList();
            for (int i = 0; i < inOrder.size(); i += 3) {
                String piece = inOrder.subList(i, Math.min(i + 3, inOrder.size())).stream()
                        .map(line -> line.replaceFirst(" (.*)", " 20261201 {\"url\": \"$1\"}")).collect(Collectors.joining("\n"));
                int start = pieces.size();
                try (GZIPOutputStream zipped = new GZIPOutputStream(pieces)) {
                    zipped.write(piece.getBytes(StandardCharsets.UTF_8));
                }
                index.append("%s 20261201\tcdx-00000.gz\t%d\t%d\t%d\n".formatted(inOrder.get(i).split(" ")[0], start, pieces.size() - start, i));
            }
        }

        @Override
        Part part(String address, long start, int length) {
            if (address.contains(broken)) {
                throw new IllegalStateException("status 403");
            }
            byte[] file = address.endsWith("cluster.idx") ? index.toString().getBytes(StandardCharsets.UTF_8) : pieces.toByteArray();
            return new Part(Arrays.copyOfRange(file, (int) start, (int) Math.min(file.length, start + length)), file.length);
        }
    }

    @Test
    void whoIsAlreadyHereOrLeftOutIsNotLookedAtAgain() {
        CompanyAddress here = CompanyAddress.of(AtsType.LEVER, "here");
        CompanyAddress agency = CompanyAddress.of(AtsType.LEVER, "agency");
        CompanyAddress kept = CompanyAddress.of(AtsType.LEVER, "kept");
        CompanyAddress fresh = CompanyAddress.of(AtsType.LEVER, "fresh");
        CompanyAddress broken = CompanyAddress.of(AtsType.LEVER, "x'); DROP TABLE company;--");
        var byHand = FindCompanies.byHand(List.of("# a note", "job_board,slug,decision,name,why", "", "LEVER,agency,leave_out,,\"agency, again\"", "LEVER,Kept,keep,Kept,"));

        assertThat(FindCompanies.toLookAt(Map.of(here, "", agency, "", kept, "", fresh, "", broken, ""), Set.of(here), byHand))
                .containsOnlyKeys(kept, fresh);
        assertThat(byHand.get(agency).why()).isEqualTo("agency, again");
    }

    @Test
    void aTownWithTheSameNameInAmericaIsNotSurelyHere() {
        assertThat(FindCompanies.isSurelyHere(ad("Dublin", "You work in our clinic in Ohio"))).isFalse();
        assertThat(FindCompanies.isSurelyHere(ad("395-Dublin-Whse", "Forklift operator, $20 an hour"))).isFalse();
        assertThat(FindCompanies.isSurelyHere(ad("Dublin", "You work in our office in Ireland"))).isTrue();
        assertThat(FindCompanies.isSurelyHere(ad("Dublin, Ireland", ""))).isTrue();
        assertThat(FindCompanies.isSurelyHere(ad("Dublin; Kraków", ""))).isTrue();
        assertThat(FindCompanies.isSurelyHere(ad("Berlin", "50.000 € a year"))).isTrue();
    }

    private static NewCompanies.Ad ad(String location, String text) {
        return new NewCompanies.Ad("Cook", location, null, "https://a.b/1", null, text);
    }

    @Test
    void aWrongWordInTheChoicesStopsTheSearch() {
        assertThatThrownBy(() -> FindCompanies.byHand(List.of("ASHBY,agency,leaveout,,"))).hasMessageContaining("leaveout");
    }

    @Test
    void halfAnEmojiIsSavedAllTheSame() {
        FileCache.write(folder.resolve("a.json"), "half \uD83D");

        assertThat(folder.resolve("a.json")).hasContent("half ?");
    }

    /** The real file and the real migrations: a wrong word would be found only on Monday. */
    @Test
    void theChoicesMadeByHandCanBeRead() throws IOException {
        Path project = Path.of("").toAbsolutePath().getParent();

        assertThat(FindCompanies.byHand(Files.readAllLines(project.resolve("infra/companies.csv"))).values()).hasSizeGreaterThan(200)
                .allSatisfy(choice -> assertThat(choice.decision()).isIn("add", "keep", "leave_out"));
        assertThat(FindCompanies.inserted(Files.readString(project.resolve("collection/src/main/resources/db/migration/V5__add_companies.sql"))))
                .hasSize(1_927);
    }
}
