package io.github.luigiiorio.jobfinder.online;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.UnaryOperator;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * .github/put-online.sh with a made-up AWS, which keeps in a file the version of each service, and a made-up site, whose pages depend on
 * the version that is online there. "v1" is online at the start.
 */
@EnabledOnOs(OS.LINUX)
class PutOnlineTest {

    private static final Path SCRIPT = Path.of("").toAbsolutePath().getParent().resolve(".github/put-online.sh");
    private static final String GOOD_PAGE = "<html><a href=\"/postings/7\">Job</a><a href=\"/jobs/berlin\">Berlin</a><a href=\"/postings/7/original\">Apply</a></html>";

    @TempDir
    private Path folder;
    private HttpServer site;
    /** What a version of the site does to its pages: a version that is not here is good. */
    private Map<String, UnaryOperator<String>> mistakes = Map.of();
    /** The versions that AWS cannot start. */
    private String doNotStart = "";
    /** The versions that AWS is still starting when it stops waiting. */
    private String notInTime = "";
    private int pagesToFail;

    private record Result(int exit, String output) {
    }

    @BeforeEach
    void versionOneIsOnline() throws Exception {
        Path aws = Files.createDirectories(folder.resolve("bin")).resolve("aws");
        Files.writeString(aws, """
                #!/usr/bin/env bash
                value() { while [ $# -gt 0 ]; do if [ "$1" = "$name" ]; then echo "$2"; return; fi; shift; done; }
                name=--service service=$(value "$@")
                name=--services services=$(value "$@")
                name=--task-definition task=$(value "$@")
                case "$1 $2" in
                  "ecs describe-services") cat "$services";;
                  "ecs describe-task-definition") echo '{"revision": 1, "containerDefinitions": [{"image": "old", "cpu": 5}]}';;
                  "ecs register-task-definition") jq -r '.containerDefinitions[0].image' task.json | tee -a registered;;
                  "ecs update-service") if [[ " $DO_NOT_START " != *" $task "* ]]; then echo "$task" > "$service"; fi;;
                  "ecs wait") if [[ " $NOT_IN_TIME " == *" $(cat "$services") "* ]]; then exit 255; fi;;
                  *) echo "Not expected: $*" >&2; exit 1;;
                esac
                """);
        aws.toFile().setExecutable(true);
        versionOneIsOnlineAgain();
        Files.writeString(folder.resolve("jobfinder-reading"), "store:reading-v1\n");

        site = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        site.createContext("/", this::answer);
        site.start();
    }

    @AfterEach
    void closeTheSite() {
        site.stop(0);
    }

    @Test
    void aGoodVersionGoesOnlineWithTheOtherTwoServices() throws Exception {
        Result result = putOnline("v2");

        assertThat(result.exit()).as(result.output()).isZero();
        assertThat(online("jobfinder")).isEqualTo("store:v2");
        assertThat(online("jobfinder-reading")).isEqualTo("store:reading-v2");
        assertThat(online("registered")).endsWith("store:collection-v2");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/jobs", "/?where=EVERYWHERE&levels=JUNIOR", "/jobs/berlin", "/postings/7"})
    void ifOnePageDoesNotWorkTheVersionBeforeComesBack(String broken) throws Exception {
        mistakes = Map.of("store:v2", address -> address.equals(broken) ? null : GOOD_PAGE);

        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("::error::The new version of the site does not work: " + broken + " answers 500. The one before is online again, and works");
        assertThat(online("jobfinder")).isEqualTo("store:v1");
        assertThat(online("jobfinder-reading")).isEqualTo("store:reading-v1");
        assertThat(online("registered")).doesNotContain("collection");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html><a href=\"/postings/7\">Job</a><a href=\"/jobs/berlin\">Berl", "<html>No jobs</html>"})
    void aPageCutHalfwayOrWithoutJobsDoesNotWork(String page) throws Exception {
        mistakes = Map.of("store:v2", address -> page);

        assertThat(putOnline("v2").exit()).isEqualTo(1);
        assertThat(online("jobfinder")).isEqualTo("store:v1");
    }

    @Test
    void aPageThatFailsForAMomentIsNotABrokenSite() throws Exception {
        pagesToFail = 2;

        Result result = putOnline("v2");

        assertThat(result.exit()).as(result.output()).isZero();
        assertThat(result.output()).contains("Try 2: / answers 500");
        assertThat(online("jobfinder")).isEqualTo("store:v2");
    }

    @Test
    void afterABrokenVersionTheNextOneIsComparedWithTheLastGoodOne() throws Exception {
        mistakes = Map.of("store:v2", address -> null, "store:v3", address -> null);

        putOnline("v2");
        putOnline("v3");
        assertThat(online("jobfinder")).isEqualTo("store:v1");

        assertThat(putOnline("v4").exit()).isZero();
        assertThat(online("jobfinder")).isEqualTo("store:v4");
    }

    @Test
    void aVersionThatDoesNotStartIsLeftToAws() throws Exception {
        doNotStart = "store:v2";

        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("::error::The new version of jobfinder is not online: it did not start, and AWS kept the other version");
        assertThat(online("jobfinder-reading")).isEqualTo("store:reading-v1");
    }

    /** For example because the new version changed the database in a way that the old one cannot use. */
    @Test
    void ifTheVersionBeforeDoesNotStartAnyMoreTheErrorSaysIt() throws Exception {
        mistakes = Map.of("store:v2", address -> null);
        doNotStart = "store:v1";

        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("The one before is not back: it did not start, and AWS kept the other version");
        assertThat(online("jobfinder")).isEqualTo("store:v2");
    }

    @Test
    void ifAwsDoesNotFinishInTimeTheErrorDoesNotSayWhatIsOnline() throws Exception {
        notInTime = "store:v2";
        assertThat(putOnline("v2").output()).contains("::error::The new version of jobfinder is not online: AWS did not answer, or did not finish in time");

        versionOneIsOnlineAgain();
        mistakes = Map.of("store:v2", address -> null);
        notInTime = "store:v1";
        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("The one before is not back: AWS did not answer, or did not finish in time").doesNotContain("did not start");
    }

    /** The new version can be the correction, or half of it. */
    @Test
    void aSiteThatWasAlreadyBrokenDoesNotGoBack() throws Exception {
        mistakes = Map.of("store:v1", address -> null, "store:v2", address -> null);

        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("It did not work before this update either, so the new version stays online");
        assertThat(online("jobfinder")).isEqualTo("store:v2");
        assertThat(online("jobfinder-reading")).isEqualTo("store:reading-v2");
    }

    @Test
    void ifTheVersionBeforeDoesNotWorkEitherTheErrorSaysIt() throws Exception {
        // The database stops during the update
        mistakes = Map.of("store:v2", address -> {
            mistakes = Map.of("store:v1", other -> null, "store:v2", other -> null);
            return null;
        });

        Result result = putOnline("v2");

        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.output()).contains("The version before is online again, and it does not work either: / answers 500");
        assertThat(online("jobfinder")).isEqualTo("store:v1");
    }

    // ---- The made-up AWS and site

    private Result putOnline(String version) throws Exception {
        ProcessBuilder builder = new ProcessBuilder("bash", SCRIPT.toString()).directory(folder.toFile()).redirectErrorStream(true);
        builder.environment().putAll(Map.of("PATH", folder.resolve("bin") + ":" + System.getenv("PATH"), "REPOSITORY", "store", "GITHUB_SHA", version,
                "DO_NOT_START", doNotStart, "NOT_IN_TIME", notInTime, "SITE", "http://localhost:" + site.getAddress().getPort(), "PAUSE", "0", "NO_PROXY", "localhost"));
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new Result(process.waitFor(), output);
    }

    private void versionOneIsOnlineAgain() throws IOException {
        Files.writeString(folder.resolve("jobfinder"), "store:v1\n");
    }

    private String online(String service) throws IOException {
        Path file = folder.resolve(service);
        return Files.exists(file) ? Files.readString(file).strip() : "";
    }

    private void answer(HttpExchange exchange) throws IOException {
        String page = mistakes.getOrDefault(online("jobfinder"), address -> GOOD_PAGE).apply(exchange.getRequestURI().toString());
        if (online("jobfinder").equals("store:v2") && pagesToFail > 0) {
            pagesToFail--;
            page = null;
        }
        byte[] body = (page == null ? "Something went wrong" : page).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(page == null ? 500 : 200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
