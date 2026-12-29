package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * The two scripts of .github/workflows/new-companies.yml, on a small repository and with a "gh" that only writes down what it is
 * asked. Each test is one Monday: keep-choices.sh, the search, new-companies.sh.
 */
@EnabledOnOs(OS.LINUX)
class WeeklyJobTest {

    private static final Path SCRIPTS = Path.of("").toAbsolutePath().getParent().resolve(".github");
    private static final String MIGRATIONS = "collection/src/main/resources/db/migration/";
    private static final String CSV = "infra/companies.csv";

    @TempDir
    private Path folder;
    private Path origin;
    private Path found;
    private int mondays;
    /** The number of the pull request that is open, or nothing. */
    private String open = "";
    private boolean allowed = true;

    private record Result(int exit, String output, String asked) {
    }

    @BeforeEach
    void aRepository() throws Exception {
        origin = folder.resolve("origin");
        Path gh = Files.createDirectories(folder.resolve("bin")).resolve("gh");
        Files.writeString(gh, """
                #!/usr/bin/env bash
                echo "$*" >> "$ASKED"
                case "$*" in
                  *state=open*length) [ -n "$OPEN" ] && echo 1 || echo 0;;
                  *state=open*) echo "$OPEN";;
                  *"-f base=main"*) [ "$ALLOWED" = true ];;
                esac
                """);
        gh.toFile().setExecutable(true);
        run(folder, "git", "init", "-q", "-b", "main", origin.toString());
        commit("main", Map.of(CSV, "# choices\nASHBY,one,keep,One,\nASHBY,two,keep,Two,\n", MIGRATIONS + "V1__a.sql", "x", "README.md", "2,000+ companies"));
    }

    @Test
    void theFirstTimeItOpensAPullRequestAndStartsItsTests() throws Exception {
        Result result = monday("V2__new.sql", "");

        assertThat(result.exit()).as(result.output()).isZero();
        assertThat(result.asked()).contains("-f base=main -f head=new-companies", "workflow run ci.yml --ref new-companies");
        assertThat(filesOf("new-companies")).contains(MIGRATIONS + "V2__new.sql");
        assertThat(filesOf("main")).doesNotContain(MIGRATIONS + "V2__new.sql");
        assertThat(show("new-companies", "README.md")).isEqualTo("2,100+ companies");
    }

    @Test
    void theOpenOneIsBroughtUpToDateWithTheChoicesWrittenThere() throws Exception {
        monday("V2__new.sql", "");
        open = "7";
        commit("new-companies", Map.of(CSV, "# choices\nASHBY,one,leave_out,One,\nASHBY,two,keep,Two,\nLEVER,theirs,keep,Theirs,"));
        commit("main", Map.of(CSV, "# choices\nASHBY,one,keep,One,\nASHBY,two,keep,Two,\nLEVER,ours,add,Ours,\n"));

        Result result = monday("V3__newer.sql", "");

        assertThat(result.exit()).as(result.output()).isZero();
        assertThat(result.asked()).contains("-X PATCH repos/me/app/pulls/7 -F title").doesNotContain("base=main -f");
        assertThat(filesOf("new-companies")).contains(MIGRATIONS + "V3__newer.sql").doesNotContain(MIGRATIONS + "V2__new.sql");
        assertThat(show("new-companies")).isEqualTo("# choices\nASHBY,one,leave_out,One,\nASHBY,two,keep,Two,\nLEVER,ours,add,Ours,\nLEVER,theirs,keep,Theirs,\n");
    }

    @Test
    void whatIsWrittenThereDuringTheSearchIsNotLost() throws Exception {
        monday("V2__new.sql", "");
        open = "7";
        Path clone = cloned();
        keepChoices(clone);
        commit("new-companies", Map.of(CSV, "ASHBY,late,keep,Late,\n"));

        Result result = newCompanies(clone, "V2__new.sql", "");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("Somebody wrote on it during the search");
        assertThat(show("new-companies")).isEqualTo("ASHBY,late,keep,Late,\n");
    }

    @Test
    void aSearchThatIsNotCompleteDoesNotReplaceTheOpenOne() throws Exception {
        monday("V2__new.sql", "");
        open = "7";

        Result result = monday("V2__less.sql", "GREENHOUSE stopped answering");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("::error title=Not looked at::GREENHOUSE stopped answering");
        assertThat(result.asked()).doesNotContain("PATCH");
        assertThat(filesOf("new-companies")).contains(MIGRATIONS + "V2__new.sql");
    }

    @Test
    void aSearchThatIsNotCompleteOpensTheFirstOneAndEndsInRed() throws Exception {
        Result result = monday("V2__new.sql", "GREENHOUSE stopped answering");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.asked()).contains("-f base=main -f head=new-companies", "workflow run");
    }

    /** With leave_out for all of them, the old migration must not stay there ready to be merged. */
    @Test
    void ifNoCompanyIsLeftOnlyTheChoicesStay() throws Exception {
        monday("V2__new.sql", "");
        open = "7";
        commit("new-companies", Map.of(CSV, "# choices\nASHBY,one,keep,One,\nASHBY,two,keep,Two,\nLEVER,new,leave_out,,\n"));

        Result result = monday("", "");

        assertThat(result.exit()).as(result.output()).isZero();
        assertThat(filesOf("new-companies")).doesNotContain(MIGRATIONS + "V2__new.sql");
        assertThat(show("new-companies")).endsWith("LEVER,new,leave_out,,\n");
    }

    @Test
    void ifNothingIsLeftTheOpenOneIsClosed() throws Exception {
        monday("V2__new.sql", "");
        open = "7";

        assertThat(monday("", "").asked()).contains("-X PATCH repos/me/app/pulls/7 -f state=closed");
        open = "";
        assertThat(monday("", "").asked()).doesNotContain("PATCH", "base=main -f");
    }

    @Test
    void withoutTheSettingItSaysWhichOneIsMissing() throws Exception {
        allowed = false;

        Result result = monday("V2__new.sql", "");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("Allow GitHub Actions to create and approve pull requests", "https://github.com/me/app/settings/actions");
    }

    // ---- One Monday

    private Result monday(String migration, String stopped) throws Exception {
        Path clone = cloned();
        keepChoices(clone);
        return newCompanies(clone, migration, stopped);
    }

    private Path cloned() throws Exception {
        Path clone = folder.resolve("monday" + ++mondays);
        run(folder, "git", "clone", "-q", "-b", "main", origin.toString(), clone.toString());
        found = clone.resolve("found");
        return clone;
    }

    private void keepChoices(Path clone) throws Exception {
        Result result = run(clone, "bash", SCRIPTS.resolve("keep-choices.sh").toString(), "found");
        assertThat(result.exit()).as(result.output()).isZero();
        Files.copy(clone.resolve(CSV), found.resolve("companies.csv"));
        run(clone, "git", "checkout", "-q", "--", CSV); // the second script runs on another computer
    }

    private Result newCompanies(Path clone, String migration, String stopped) throws Exception {
        Files.createDirectories(found.resolve("migration"));
        if (!migration.isEmpty()) {
            Files.writeString(found.resolve("migration").resolve(migration), "INSERT");
        }
        Files.writeString(found.resolve("stopped.txt"), stopped);
        Files.writeString(found.resolve("README.md"), migration.isEmpty() ? "2,000+ companies" : "2,100+ companies");
        Files.writeString(found.resolve("title.txt"), "Add 1 new company");
        Files.writeString(found.resolve("summary.md"), "the numbers");
        return run(clone, "bash", SCRIPTS.resolve("new-companies.sh").toString(), "found");
    }

    // ---- The repository

    private void commit(String branch, Map<String, String> files) throws Exception {
        run(origin, "git", "checkout", "-q", branch);
        for (var file : files.entrySet()) {
            Path path = origin.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
        }
        run(origin, "git", "add", "-A");
        assertThat(run(origin, "git", "-c", "user.name=me", "-c", "user.email=me@example.com", "commit", "-q", "-m", "change").exit()).isZero();
        run(origin, "git", "checkout", "-q", "--detach"); // a branch that is checked out cannot be pushed to
    }

    private List<String> filesOf(String branch) throws Exception {
        return run(origin, "git", "ls-tree", "-r", "--name-only", branch).output().lines().toList();
    }

    private String show(String branch) throws Exception {
        return show(branch, CSV);
    }

    private String show(String branch, String file) throws Exception {
        return run(origin, "git", "show", branch + ":" + file).output();
    }

    private Result run(Path where, String... command) throws Exception {
        Path asked = folder.resolve("asked.txt");
        Files.writeString(asked, "");
        ProcessBuilder builder = new ProcessBuilder(new ArrayList<>(List.of(command))).directory(where.toFile()).redirectErrorStream(true);
        builder.environment().putAll(Map.of("PATH", folder.resolve("bin") + ":" + System.getenv("PATH"), "ASKED", asked.toString(), "OPEN", open,
                "ALLOWED", "" + allowed, "GITHUB_REPOSITORY", "me/app", "GITHUB_REPOSITORY_OWNER", "me", "GITHUB_SERVER_URL", "https://github.com",
                "GITHUB_STEP_SUMMARY", folder.resolve("page.md").toString()));
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
        return new Result(process.exitValue(), output, Files.readString(asked));
    }
}
