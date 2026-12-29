package io.github.luigiiorio.jobfinder.apidocs;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The public page /swagger-ui.html. The addresses and the answers come from the code, the words from its annotations. */
@Configuration(proxyBeanMethods = false)
public class ApiDocs {

    /**
     * Shows a lock in the docs, with @SecurityRequirement. It protects nothing: SecurityConfiguration does it, and
     * ApiDocsTest checks that the two agree.
     */
    public static final String PASSWORD = "Administrator password";

    @Bean
    OpenAPI presentation() {
        return new OpenAPI()
                .info(new Info().title("JobFinder API").version("v1").description("""
                        Developer jobs all over Europe, where an EU citizen needs no visa. JobFinder collects them from the companies' own \
                        pages, and Claude reads the whole ad and extracts the facts.

                        The filters of the site are not here: the answers have every open job, and the facts to filter them.

                        Everybody can call the addresses without a lock. XX only for the administrator, and without the password they answer 401."""))
                .externalDocs(new ExternalDocumentation()
                        .description("Source code on GitHub").url("https://github.com/LuigiIorio/JobFinder"))
                // The same site that shows the page, whatever its address is
                .servers(List.of(new Server().url("/").description("This site")))
                .tags(List.of(
                        new Tag().name("Jobs").description("The jobs found so far"),
                        new Tag().name("Sync").description("How the collection of the jobs is going"),
                        new Tag().name("Analysis").description("Claude reads the ads and extracts the facts"),
                        new Tag().name("Problems").description("What the visitors report")))
                .components(new Components().addSecuritySchemes(PASSWORD,
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
    }

    /** Every address with a lock can also answer 401. */
    @Bean
    OpenApiCustomizer answerWithoutThePassword() {
        return docs -> docs.getPaths().values().stream()
                .flatMap(address -> address.readOperations().stream())
                .filter(operation -> operation.getSecurity() != null)
                .forEach(operation -> operation.getResponses()
                        .addApiResponse("401", new ApiResponse().description("The password is missing or wrong")));
    }

    /** In an annotation every example is a text, also null: this one is written without quotation marks. */
    @Bean
    OpenApiCustomizer emptyExamples() {
        return docs -> docs.getComponents().getSchemas().values().stream()
                .filter(schema -> schema.getProperties() != null)
                .flatMap(schema -> ((Map<String, Schema<?>>) schema.getProperties()).values().stream())
                .filter(field -> "null".equals(field.getExample()))
                .forEach(field -> field.setExample(null));
    }
}
