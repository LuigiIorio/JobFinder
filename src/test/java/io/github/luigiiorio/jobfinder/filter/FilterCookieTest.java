package io.github.luigiiorio.jobfinder.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.filter.FilterForm.Where;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The filters go to the browser and come back. The browser can send anything: it must never break the page. */
class FilterCookieTest {

    private final FilterCookie cookie = new FilterCookie(JsonMapper.builder().build());

    @Test
    void theFiltersComeBackAsTheyWere() {
        FilterSettings filters = cookie.read(cookie.write(new FilterForm(Where.CITIES, List.of("IT"),
                List.of("Berlin", "Düsseldorf", "Atlantis"), FilterMode.WEAK, 1, 3, FilterMode.STRICT,
                List.of(Seniority.JUNIOR, Seniority.MID), FilterMode.OFF, List.of("English", "Klingon"), FilterMode.STRICT,
                FilterMode.WEAK), true).getValue());

        assertThat(filters).usingRecursiveComparison().isEqualTo(settings(List.of("Berlin", "Düsseldorf")));
    }

    private static FilterSettings settings(List<String> cities) {
        FilterSettings settings = new FilterSettings();
        settings.searchCities(cities, FilterMode.WEAK);
        settings.filterYears(1, 3, FilterMode.STRICT);
        settings.filterLevels(List.of(Seniority.JUNIOR, Seniority.MID), FilterMode.OFF);
        settings.filterLanguages(List.of("English"), FilterMode.STRICT);
        settings.filterRelocation(FilterMode.WEAK);
        return settings;
    }

    @Test
    void withoutFiltersOrWithBrokenOnesTheVisitorStartsFromTheBeginning() {
        List<String> broken = new ArrayList<>(List.of("", "not base64!", encoded("not json"), encoded("[]"),
                encoded("{\"yearsMode\":\"SOMETIMES\"}"), encoded("{\"minYears\":5,\"maxYears\":3}"),
                encoded("{\"where\":\"CITIES\",\"cities\":[\"Berlin\"],\"locationMode\":\"OFF\"}")));
        broken.add(null);

        assertThat(broken).allSatisfy(value ->
                assertThat(cookie.read(value)).usingRecursiveComparison().isEqualTo(new FilterSettings()));
    }

    /** Browsers refuse a cookie bigger than 4096 bytes, and the filters would be lost without a word. */
    @Test
    void evenWithEveryChoiceTickedTheBrowserAcceptsIt() {
        List<String> everyCity = Cities.all().values().stream().flatMap(List::stream).toList();
        FilterForm everything = new FilterForm(Where.CITIES, null, everyCity, FilterMode.STRICT, 0, 30, FilterMode.STRICT,
                List.of(Seniority.values()), FilterMode.STRICT, FilterChoices.LANGUAGES, FilterMode.STRICT, FilterMode.STRICT);

        assertThat(cookie.write(everything, true).toString()).hasSizeLessThan(4096);
    }

    private static String encoded(String json) {
        return Base64.getUrlEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
