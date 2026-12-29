package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.sun.net.httpserver.HttpServer;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Uses the real SDK against a fake Claude running on this machine: no key and no money needed. */
class ClaudeClientTest {

    private static final String FACTS = """
            {"softwareDeveloper": {"source": "STATED", "evidence": "Backend Developer", "value": true},
             "place": {"source": "STATED", "evidence": "Berlin, Germany", "countries": ["DE"], "cities": ["Berlin"]},
             "minYears": {"sentence": "2+ years of experience with Java", "value": 2},
             "seniority": {"explanation": "Asks for 2 years.", "value": "JUNIOR"},
             "requiredLanguages": {"source": "NOT_STATED", "evidence": "", "languages": []},
             "residenceRequired": {"source": "NOT_STATED", "evidence": ""},
             "workMode": {"source": "NOT_STATED", "evidence": ""},
             "contractType": {"source": "NOT_STATED", "evidence": ""},
             "requiredProgrammingLanguages": {"sentence": "2+ years of experience with Java",
                 "languages": [{"name": "Java", "minYears": 2, "oneIsEnough": false}]},
             "techStack": ["Java"]}""";

    private HttpServer server;
    private String request;
    private String path;
    private int requests;
    private final JsonMapper json = new JsonMapper();
    private ClaudeClient claude;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
        claude = new ClaudeClient(AnthropicOkHttpClient.builder()
                .apiKey("test").baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).maxRetries(0).build());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsTheFactsAndTheTokensUsed() {
        claudeAnswers(200, message("end_turn", FACTS));

        ClaudeClient.Answer answer = claude.read(TestAnswers.TEXT, ClaudeModel.OPUS);

        assertThat(answer.problem()).isNull();
        assertThat(answer.usage()).isEqualTo(new TokenUsage(3000, 0, 1200, 500));
        assertThat(answer.usage().dollars(ClaudeModel.OPUS)).isEqualByComparingTo("0.02224");
        Facts facts = AnswerChecker.check(answer.facts(), TestAnswers.TEXT);
        assertThat(facts.minYears()).isEqualTo(2);
        assertThat(facts.seniority()).isEqualTo(Seniority.JUNIOR);
        assertThat(facts.workMode()).isNull();
        assertThat(facts.programmingLanguages()).containsExactly(new ProgrammingLanguage("Java", 2, false));
    }

    @Test
    void sendsTheAdTheInstructionsAndTheFormToFillIn() {
        claudeAnswers(200, message("end_turn", FACTS));

        claude.read(TestAnswers.TEXT, ClaudeModel.OPUS);

        assertThat(request).contains("\"claude-opus-5-6\"", "Fluent English is required", "You read job ads",
                "\"json_schema\"", "\"NOT_STATED\"", "residenceRequired", "\"cache_control\"");
    }

    /** The two answers of an ad that contradicts itself go through the real SDK too. */
    @Test
    void sendsTheWorkModeOfTheJobPageAndReadsBothSides() {
        claudeAnswers(200, message("end_turn", FACTS.replace("\"workMode\": {\"source\": \"NOT_STATED\", \"evidence\": \"\"}", """
                "workMode": {"source": "UNCLEAR", "evidence": "", "sides": [{"says": "HYBRID", "evidence": "Hybrid"},
                    {"says": "REMOTE", "evidence": "Fully remote"}]}""")));
        JobText text = new JobText("Backend Developer", "Berlin, Germany", WorkMode.HYBRID, "Fully remote. 2+ years of experience with Java");

        ClaudeClient.Answer answer = claude.read(text, ClaudeModel.OPUS);

        assertThat(json.readTree(request).path("messages").get(0).path("content").asString()).contains("</location>\n<work_mode>Hybrid</work_mode>\n<text>");
        assertThat(answer.problem()).isNull();
        assertThat(AnswerChecker.check(answer.facts(), text).unclear()).containsOnlyKeys(Fact.WORK_MODE);
    }

    @Test
    void everyModelHasItsNameAndItsPrice() {
        claudeAnswers(200, message("end_turn", FACTS));

        TokenUsage usage = claude.read(TestAnswers.TEXT, ClaudeModel.withId("claude-haiku-5-5")).usage();

        assertThat(request).contains("\"claude-haiku-5-5\"");
        assertThat(usage.dollars(ClaudeModel.HAIKU)).isEqualByComparingTo("0.000562");
        assertThat(usage.dollars(ClaudeModel.SONNET)).isEqualByComparingTo("0.01112");
        assertThatThrownBy(() -> ClaudeModel.withId("claude-haiku")).hasMessageContaining("unknown model claude-haiku");
    }

    @Test
    void anIncompleteOrUnreadableAnswerIsAProblemOfTheAnswer() {
        claudeAnswers(200, message("max_tokens", "{\"softwareDeveloper\": "));
        assertThat(claude.read(TestAnswers.TEXT, ClaudeModel.OPUS).problem()).contains("incomplete answer: max_tokens");

        claudeAnswers(200, message("end_turn", "{\"softwareDeveloper\": "));
        ClaudeClient.Answer unreadable = claude.read(TestAnswers.TEXT, ClaudeModel.OPUS);
        assertThat(unreadable.problem()).startsWith("unreadable answer");
        assertThat(unreadable.usage().output()).isEqualTo(500); // paid all the same
    }

    @Test
    void noAnswerIsAProblemOfClaude() {
        for (int status : new int[] {400, 401, 402, 429, 500, 529}) {
            claudeAnswers(status, "{\"type\": \"error\", \"error\": {\"type\": \"api_error\", \"message\": \"no\"}}");
            assertThatThrownBy(() -> claude.read(TestAnswers.TEXT, ClaudeModel.OPUS)).isInstanceOf(ClaudeUnavailableException.class);
        }
        server.stop(0);
        assertThatThrownBy(() -> claude.read(TestAnswers.TEXT, ClaudeModel.OPUS)).isInstanceOf(ClaudeUnavailableException.class);
    }

    @Test
    void everyAdOfABatchHasTheSameRequestAsAnAdAloneAndTheLongMemory() {
        claudeAnswers(200, message("end_turn", FACTS));
        claude.read(TestAnswers.TEXT, ClaudeModel.OPUS);
        JsonNode alone = json.readTree(request);
        claudeAnswers(200, batch("in_progress", 1, 0));

        assertThat(claude.sendBatch(Map.of("batch-1-ad-7", TestAnswers.TEXT), ClaudeModel.OPUS)).isEqualTo("msgbatch_1");

        assertThat(path).isEqualTo("POST /v1/messages/batches");
        JsonNode sent = json.readTree(request).path("requests").get(0);
        assertThat(sent.path("custom_id").asString()).isEqualTo("batch-1-ad-7");
        assertThat(sent.path("params").path("system").get(0).path("cache_control").path("ttl").asString()).isEqualTo("1h");
        assertThat(json.readTree(sent.path("params").toString().replace("\"1h\"", "\"5m\""))).isEqualTo(alone);
    }

    /** Only what comes before the ad is remembered: it must be the same, letter by letter, or the ads pay for the instructions again. */
    @Test
    void thePreparationLeavesTheSameInstructionsAndAsksForAlmostNothing() {
        claudeAnswers(200, batch("in_progress", 1, 0));
        claude.sendBatch(Map.of("batch-1-ad-7", TestAnswers.TEXT), ClaudeModel.OPUS);
        JsonNode ad = json.readTree(request).path("requests").get(0).path("params");
        claudeAnswers(200, message("max_tokens", "{"));

        TokenUsage usage = claude.prepareBatch(ClaudeModel.OPUS);

        JsonNode sent = json.readTree(request);
        assertThat(sent.path("system").toString()).isEqualTo(ad.path("system").toString());
        assertThat(sent.path("output_config").toString()).isEqualTo(ad.path("output_config").toString());
        assertThat(sent.path("model")).isEqualTo(ad.path("model"));
        assertThat(sent.path("max_tokens").asInt()).isEqualTo(1);
        assertThat(usage.output()).isEqualTo(500);
    }

    @Test
    void readsTheAnswersOfABatchAlsoTheOnesThatAreMissing() {
        claudeAnswers(200, batch("in_progress", 1, 2));
        assertThat(claude.isBatchReady("msgbatch_1")).isFalse();
        claudeAnswers(200, batch("ended", 0, 3));
        assertThat(claude.isBatchReady("msgbatch_1")).isTrue();
        claudeAnswers(200, line("a", "{\"type\": \"succeeded\", \"message\": " + message("end_turn", FACTS) + "}")
                + line("b", "{\"type\": \"expired\"}")
                + line("c", "{\"type\": \"errored\", \"error\": {\"type\": \"error\", \"error\": {\"type\": \"api_error\", \"message\": \"it broke\"}}}")
                + line("d", "{\"type\": \"succeeded\", \"message\": " + message("max_tokens", "{") + "}"));

        List<ClaudeClient.BatchAnswer> answers = new ArrayList<>();
        claude.batchAnswers("msgbatch_1", answers::add);

        assertThat(path).isEqualTo("GET /v1/messages/batches/msgbatch_1/results");
        assertThat(answers).extracting(ClaudeClient.BatchAnswer::id).containsExactly("a", "b", "c", "d");
        assertThat(AnswerChecker.check(answers.get(0).answer().facts(), TestAnswers.TEXT).minYears()).isEqualTo(2);
        assertThat(answers.get(0).answer().usage().dollarsInBatch(ClaudeModel.OPUS)).isEqualByComparingTo("0.01112");
        assertThat(answers.get(1).answer()).isNull();
        assertThat(answers.get(1).notRead()).isEqualTo("expired");
        assertThat(answers.get(2).answer()).isNull();
        assertThat(answers.get(2).notRead()).contains("it broke");
        assertThat(answers.get(3).answer().problem()).isEqualTo("incomplete answer: max_tokens");
    }

    /** Remembering the instructions for one hour costs twice the normal price, and in a batch everything costs half. */
    @Test
    void whatTheInstructionsCostInABatch() {
        TokenUsage first = new TokenUsage(0, 1_000_000, 0, 0);

        assertThat(first.dollarsWithLongMemory(ClaudeModel.OPUS)).isEqualByComparingTo("8");
        assertThat(first.dollarsInBatch(ClaudeModel.OPUS)).isEqualByComparingTo("4");
        assertThat(new TokenUsage(0, 0, 1_000_000, 0).dollarsInBatch(ClaudeModel.OPUS)).isEqualByComparingTo("0.1");
    }

    @Test
    void findsABatchByItsMomentAndItsSize() {
        claudeAnswers(200, "{\"data\": [" + batch("in_progress", 3, 0) + "], \"has_more\": false, \"first_id\": null, \"last_id\": null}");
        Instant before = Instant.parse("2026-12-28T20:59:00Z");

        assertThat(claude.findBatch(before, 3, id -> false)).contains("msgbatch_1");
        assertThat(claude.findBatch(before, 4, id -> false)).isEmpty();
        assertThat(claude.findBatch(before, 3, id -> true)).isEmpty();
        assertThat(claude.findBatch(before.plusSeconds(120), 3, id -> false)).isEmpty();
    }

    /** A batch sent twice is paid twice: after a doubt the client must not send it again on its own. */
    @Test
    void aBatchLeavesOnlyOnceAndSaysIfItCanHaveArrived() {
        ClaudeClient trying = new ClaudeClient(AnthropicOkHttpClient.builder()
                .apiKey("test").baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).maxRetries(2).build());
        for (int status : new int[] {400, 401, 402, 429, 529, 500}) {
            claudeAnswers(status, "{\"type\": \"error\", \"error\": {\"type\": \"api_error\", \"message\": \"no\"}}");
            requests = 0;
            assertThatThrownBy(() -> trying.sendBatch(Map.of("a", TestAnswers.TEXT), ClaudeModel.OPUS))
                    .isInstanceOfSatisfying(ClaudeUnavailableException.class, e -> {
                        assertThat(e.maybeArrived()).isEqualTo(status == 500);
                        assertThat(e.canWorkLater()).isEqualTo(status >= 429);
                    });
            assertThat(requests).isEqualTo(1);
        }
        server.stop(0);
        assertThatThrownBy(() -> trying.sendBatch(Map.of("a", TestAnswers.TEXT), ClaudeModel.OPUS))
                .isInstanceOfSatisfying(ClaudeUnavailableException.class, e -> assertThat(e.maybeArrived()).isTrue());
    }

    private static String batch(String status, int processing, int succeeded) {
        return """
                {"id": "msgbatch_1", "type": "message_batch", "processing_status": "%s", "created_at": "2026-12-28T21:00:00Z",
                 "expires_at": "2026-12-29T21:00:00Z", "ended_at": null, "archived_at": null, "cancel_initiated_at": null, "results_url": null,
                 "request_counts": {"processing": %d, "succeeded": %d, "errored": 0, "canceled": 0, "expired": 0}}""".formatted(status, processing, succeeded);
    }

    private static String line(String id, String result) {
        return "{\"custom_id\": \"" + id + "\", \"result\": " + result.replace("\n", " ") + "}\n";
    }

    private static String message(String stopReason, String text) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        return """
                {"id": "msg_1", "type": "message", "role": "assistant", "model": "claude-opus-5-6",
                 "content": [{"type": "text", "text": "%s", "citations": null}],
                 "stop_reason": "%s", "stop_sequence": null, "stop_details": null, "container": null,
                 "usage": {"input_tokens": 3000, "cache_creation_input_tokens": 0, "cache_read_input_tokens": 1200,
                           "output_tokens": 500}}""".formatted(escaped, stopReason);
    }

    private void claudeAnswers(int status, String body) {
        try {
            server.removeContext("/");
        } catch (IllegalArgumentException e) {
            // first answer: nothing to replace
        }
        server.createContext("/", exchange -> {
            requests++;
            path = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("content-type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }
}
