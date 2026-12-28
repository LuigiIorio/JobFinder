package io.github.luigiiorio.jobfinder.filter;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The filters of one visitor, kept in their browser. The browser sends them with every page it asks for,
 * so the app remembers nothing about its visitors, and any copy of the app can answer.
 */
@Component
public class FilterCookie {

    public static final String NAME = "filters";

    private static final Logger log = LoggerFactory.getLogger(FilterCookie.class);
    private static final Duration KEPT_FOR = Duration.ofDays(365);

    private final JsonMapper jsonMapper;

    public FilterCookie(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /** @param value null if the browser has no filters. Without filters, or with broken ones, the visitor starts from the beginning */
    public FilterSettings read(String value) {
        if (value == null) {
            return new FilterSettings();
        }
        try {
            String json = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
            FilterSettings filters = jsonMapper.readValue(json, FilterForm.class).toSettings();
            JsonNode saved = jsonMapper.readTree(json);
            if (wasOff(saved, "levelMode")) {
                filters.filterLevels(List.of());
            }
            if (wasOff(saved, "languagesMode")) {
                filters.filterLanguages(List.of());
            }
            return filters;
        } catch (RuntimeException e) {
            log.info("Filters of a visitor not readable, starting without: {}", e.toString());
            return new FilterSettings();
        }
    }

    /** Level and languages had a mode until the end of 2026, and a browser keeps its filters for a year: in 2028 this can go. */
    private static boolean wasOff(JsonNode saved, String mode) {
        return saved.path(mode).asString("").equals("OFF");
    }

    /** @param secure true if the site is on https: then the browser never sends the cookie without encryption */
    ResponseCookie write(FilterForm filters, boolean secure) {
        String json = jsonMapper.writeValueAsString(filters);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return ResponseCookie.from(NAME, value).path("/").maxAge(KEPT_FOR).httpOnly(true).sameSite("Lax").secure(secure).build();
    }
}
