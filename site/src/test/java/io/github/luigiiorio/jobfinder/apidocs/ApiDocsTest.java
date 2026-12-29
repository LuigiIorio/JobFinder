package io.github.luigiiorio.jobfinder.apidocs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The API docs say everything about every address, and say the truth about the password. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiDocsTest {

    private static final RequestPostProcessor ADMIN = httpBasic("admin", "local");

    @Autowired
    MockMvc mockMvc;

    private JsonNode docs;

    @BeforeEach
    void readTheDocs() throws Exception {
        docs = new JsonMapper().readTree(mockMvc.perform(get("/v3/api-docs").with(ADMIN)).andReturn().getResponse().getContentAsString());
    }

    @Test
    void theShortAddressOpensThePage() throws Exception {
        mockMvc.perform(get("/swagger-ui.html").with(ADMIN)).andExpect(redirectedUrl("/swagger-ui/index.html"));
    }

    /** The pages of the site are not part of the API. */
    @Test
    void theApiIsThereWithoutThePagesOfTheSite() {
        assertThat(operations()).containsOnlyKeys("GET /companies/failing", "GET /analyses", "GET /problem-reports");
    }

    @Test
    void everyAddressIsDescribed() {
        operations().forEach((address, operation) -> {
            assertThat(operation.path("summary").asString("")).as(address).isNotBlank();
            assertThat(operation.path("description").asString("")).as(address).isNotBlank();
            assertThat(operation.at("/responses/200/content").has("application/json")).as(address).isTrue();
            operation.path("parameters").forEach(parameter ->
                    assertThat(parameter.path("description").asString("")).as(address + " " + parameter).isNotBlank());
        });
    }

    /** The example of an answer is made of the examples of its fields. */
    @Test
    void everyFieldOfTheAnswersHasAnExample() {
        // Shown inside the example of a bigger field, which writes the whole map
        var insideAMap = Set.of("Origin");
        docs.at("/components/schemas").forEachEntry((name, schema) -> {
            if (!insideAMap.contains(name)) {
                schema.path("properties").forEachEntry((field, property) ->
                        assertThat(property.has("example") || property.has("$ref")).as(name + "." + field).isTrue());
            }
        });
    }

    /** Called without the password: where the docs show a lock the answer is 401, and elsewhere it is not. */
    @Test
    void theLocksAreWhereThePasswordIsReallyAsked() throws Exception {
        for (Map.Entry<String, JsonNode> operation : operations().entrySet()) {
            String[] address = operation.getKey().split(" ");
            int status = mockMvc.perform(request(HttpMethod.valueOf(address[0]), address[1])).andReturn().getResponse().getStatus();
            boolean locked = operation.getValue().has("security");
            assertThat(status == 401).as(operation.getKey()).isEqualTo(locked);
            assertThat(operation.getValue().path("responses").has("401")).as(operation.getKey()).isEqualTo(locked);
        }
        assertThat(operations().get("GET /analyses").has("security")).isTrue();
    }

    private Map<String, JsonNode> operations() {
        Map<String, JsonNode> operations = new TreeMap<>();
        docs.path("paths").forEachEntry((path, methods) -> methods.forEachEntry((method, operation) ->
                operations.put(method.toUpperCase(Locale.ROOT) + " " + path, operation)));
        return operations;
    }
}
