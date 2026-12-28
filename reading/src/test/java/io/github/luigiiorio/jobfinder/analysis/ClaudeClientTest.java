package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
            request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("content-type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }
}
