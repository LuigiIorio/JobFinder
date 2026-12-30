package io.github.luigiiorio.jobfinder.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Relocation;
import io.github.luigiiorio.jobfinder.filter.FilterSettings.Where;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The filters in the browser of a visitor, who can change them by hand. */
class FilterCookieTest {

    private final FilterCookie cookie = new FilterCookie(JsonMapper.builder().build());

    @Test
    void theFiltersComeBackAsTheyWere() {
        FilterSettings filters = new FilterSettings(Where.CITIES, null, List.of("Berlin", "Düsseldorf"), List.of(Seniority.JUNIOR, Seniority.MID),
                List.of("English"), List.of(WorkMode.REMOTE), List.of(Relocation.OPEN_TO_RELOCATION));

        assertThat(cookie.read(cookie.write(filters, true).getValue())).isEqualTo(filters);
        assertThat(cookie.fromJson(cookie.toJson(filters))).isEqualTo(filters);
    }

    @Test
    void withoutFiltersOrWithBrokenOnesTheVisitorStartsFromTheBeginning() {
        List<String> broken = new ArrayList<>(List.of("", "not base64!", encoded("not json"), encoded("[]"), encoded("{\"levels\":[\"BOSS\"]}")));
        broken.add(null);

        assertThat(broken).allSatisfy(value -> assertThat(cookie.read(value)).isEqualTo(FilterSettings.NONE));
    }

    /** Until the end of 2026 there were the years and a mode for each filter, and a browser keeps its filters for a year. */
    @Test
    void theFiltersSavedBeforeStillWork() {
        assertThat(saved("STRICT", "STRICT", "OFF")).isEqualTo(new FilterSettings(Where.CITIES, null, List.of("Berlin"), List.of(Seniority.JUNIOR),
                List.of("English"), null, null));
        assertThat(saved("OFF", "WEAK", "OFF")).satisfies(filters -> {
            assertThat(filters.levels()).isEmpty();
            assertThat(filters.languages()).containsExactly("English");
        });
        assertThat(saved("STRICT", "OFF", "OFF").languages()).isEmpty();
        assertThat(saved("STRICT", "STRICT", "STRICT").relocation()).containsExactly(Relocation.OPEN_TO_RELOCATION);
        assertThat(saved("STRICT", "STRICT", "WEAK").relocation()).isEmpty();
    }

    /** Until 30 December 2026 the relocation had two choices. The version before reads what this one saves, and the other way round. */
    @Test
    void ofTheTwoOldChoicesOnTheRelocationOnlyOneIsTheButtonOfToday() {
        String old = "{\"where\":\"EVERYWHERE\",\"countries\":[],\"cities\":[],\"levels\":[\"JUNIOR\"],\"languages\":[],\"workModes\":[],\"relocation\":[%s]}";
        FilterSettings junior = new FilterSettings(null, null, null, List.of(Seniority.JUNIOR), null, null, null);
        FilterSettings juniorWhoMoves = junior.withRelocation(List.of(Relocation.OPEN_TO_RELOCATION));

        assertThat(cookie.fromJson(old.formatted("\"OPEN_TO_RELOCATION\""))).isEqualTo(juniorWhoMoves);
        assertThat(cookie.fromJson(old.formatted("\"NOT_ONLY_RESIDENTS\",\"OPEN_TO_RELOCATION\""))).isEqualTo(juniorWhoMoves);
        assertThat(cookie.fromJson(old.formatted("\"NOT_ONLY_RESIDENTS\""))).isEqualTo(junior);
        assertThat(cookie.toJson(juniorWhoMoves)).isEqualTo(old.formatted("\"OPEN_TO_RELOCATION\""));
    }

    private FilterSettings saved(String levelMode, String languagesMode, String relocationMode) {
        return cookie.read(encoded("""
                {"where":"CITIES","countries":[],"cities":["Berlin"],"locationMode":"WEAK","minYears":null,"maxYears":3,"yearsMode":"STRICT",
                "levels":["JUNIOR"],"levelMode":"%s","languages":["English"],"languagesMode":"%s","relocationMode":"%s"}"""
                .formatted(levelMode, languagesMode, relocationMode)));
    }

    /** Browsers refuse a cookie bigger than 4096 bytes, and the filters would be lost without a word. */
    @Test
    void evenWithEveryChoiceTickedTheBrowserAcceptsIt() {
        List<String> everyCity = Cities.all().values().stream().flatMap(List::stream).toList();
        FilterSettings everything = new FilterSettings(Where.CITIES, null, everyCity, Arrays.asList(Seniority.values()), FilterChoices.LANGUAGES,
                Arrays.asList(WorkMode.values()), Arrays.asList(Relocation.values()));

        assertThat(cookie.write(everything, true).toString()).hasSizeLessThan(4096);
    }

    private static String encoded(String json) {
        return Base64.getUrlEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
