package io.github.luigiiorio.jobfinder.filter;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The filters of a visitor without a login, kept in their browser. The browser sends them with every page it asks for,
 * so any copy of the app can answer. The filters of an account are the same JSON, saved in the database.
 */
@Component
class FilterCookie {

    static final String NAME = "filters";

    private static final Logger log = LoggerFactory.getLogger(FilterCookie.class);
    private static final Duration KEPT_FOR = Duration.ofDays(365);

    private final JsonMapper jsonMapper;

    FilterCookie(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /** @param value null if the browser has no filters. Without filters, or with broken ones, the visitor starts from the beginning */
    FilterSettings read(String value) {
        return readable(value).orElse(FilterSettings.NONE);
    }

    /** Empty if there are no filters, or if they cannot be used. */
    Optional<FilterSettings> readable(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return parse(new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            log.info("Filters of a visitor not readable, starting without: {}", e.toString());
            return Optional.empty();
        }
    }

    FilterSettings fromJson(String json) {
        return parse(json).orElse(FilterSettings.NONE);
    }

    String toJson(FilterSettings filters) {
        return jsonMapper.writeValueAsString(filters);
    }

    private Optional<FilterSettings> parse(String json) {
        try {
            FilterSettings filters = jsonMapper.readValue(json, FilterSettings.class);
            JsonNode saved = jsonMapper.readTree(json);
            if (wasOff(saved, "levelMode")) {
                filters = filters.withLevels(List.of());
            }
            if (wasOff(saved, "languagesMode")) {
                filters = filters.withLanguages(List.of());
            }
            return Optional.of(switch (saved.path("relocationMode").asString("")) {
                case "WEAK" -> filters.withRelocation(List.of(Relocation.NOT_ONLY_RESIDENTS));
                case "STRICT" -> filters.withRelocation(List.of(Relocation.OPEN_TO_RELOCATION));
                default -> filters;
            });
        } catch (RuntimeException e) {
            log.info("Filters of a visitor not readable, starting without: {}", e.toString());
            return Optional.empty();
        }
    }

    /**
     * Until the end of 2026 the filters had modes, and there was one on the years. A browser keeps its filters for a year, so in 2028
     * everything about the modes can go. What has no meaning any more, like the years, is ignored.
     */
    private static boolean wasOff(JsonNode saved, String mode) {
        return saved.path(mode).asString("").equals("OFF");
    }

    /** @param secure true if the site is on https: then the browser never sends the cookie without encryption */
    ResponseCookie write(FilterSettings filters, boolean secure) {
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(toJson(filters).getBytes(StandardCharsets.UTF_8));
        return ResponseCookie.from(NAME, value).path("/").maxAge(KEPT_FOR).httpOnly(true).sameSite("Lax").secure(secure).build();
    }
}
