package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

/**
 * The button for light or dark (theme.js). No database here: the pages are written from the real templates, and the files of the
 * site are read as they are. What a browser does with them is tried by BrowserTest: a click, and that it is remembered.
 */
class ThemeTest {

    private static final Map<String, Object> VISITOR = Map.of("visitor", new Visitor(false, true), "beta", true);

    private final SpringTemplateEngine templates = templates();

    /** What the line at the top asks about who is looking. */
    public record Visitor(boolean loggedIn, boolean loginPossible) {
    }

    /** The script is in the head and does not wait: it runs before the page is drawn, so the wrong colors are never seen. */
    @Test
    void everyPageChoosesItsColorsBeforeItIsDrawnAndHasTheButton() {
        Map<String, Object> privacy = new LinkedHashMap<>(VISITOR);
        privacy.putAll(Map.of("deleted", false, "monthsKept", 24, "reportMonthsKept", 12));
        List<String> pages = List.of(page("contact", VISITOR), page("privacy", privacy), page("error", Map.of("status", 404)),
                page("error", Map.of("status", 500)));

        assertThat(pages).allSatisfy(page -> {
            assertThat(page).containsSubsequence("<head>", "href=\"/jobfinder.css\">", "<script src=\"/theme.js\"></script>", "</head>",
                    "<nav class=\"top\"", "<button type=\"button\" class=\"theme\" id=\"theme\" aria-label=\"Dark theme\" aria-pressed=\"false\" hidden>",
                    "<svg class=\"moon\" viewBox=\"0 0 24 24\" aria-hidden=\"true\"", "<svg class=\"sun\" viewBox=\"0 0 24 24\" aria-hidden=\"true\"",
                    "</button>", "</nav>");
            assertThat(Pattern.compile("id=\"theme\"").matcher(page).results()).hasSize(1);
            // The site never knows the choice: the page that leaves it is the same for everybody
            assertThat(page).doesNotContain("data-theme");
        });
    }

    /** A new page gets the script and the button only if it takes the head and the top of the others. */
    @Test
    void everyPageTakesTheHeadAndTheButtonOfTheOthers() {
        List<String> pages = files("/templates").stream().map(ThemeTest::read).filter(page -> page.contains("<head>"))
                .filter(page -> !page.contains("th:fragment=\"tags(")).toList();

        assertThat(pages).hasSizeGreaterThanOrEqualTo(11).allSatisfy(page -> {
            assertThat(page).contains("th:replace=\"~{head :: tags(");
            assertThat(page).containsAnyOf("th:replace=\"~{top :: links(", "th:replace=\"~{top :: theme}\"");
        });
        assertThat(read("/templates/top.html")).containsSubsequence("th:fragment=\"links(current)\"", "th:replace=\"~{top :: theme}\"", "</nav>");
    }

    /** The browser runs only the scripts that are files of the site: one written inside a page would be refused, and nothing would say it. */
    @Test
    void noPageHasAScriptWrittenInside() {
        assertThat(files("/templates")).allSatisfy(file -> {
            String page = read(file).replaceAll("<script type=\"application/ld\\+json\".*?</script>", ""); // data for the search engines, not a script
            assertThat(Pattern.compile("<script(?![^>]*\\bth:src=\"@\\{/[a-z-]+\\.js}\")[^>]*>").matcher(page).results()).isEmpty();
            assertThat(Pattern.compile("<script[^>]*>(?!</script>)").matcher(page).results()).isEmpty();
            assertThat(Pattern.compile("\\son[a-z]+\\s*=").matcher(page).results()).isEmpty();
        });
    }

    /** The dark colors are written twice, for the device and for the button: with a difference the site would have two darks. */
    @Test
    void theDarkOfTheButtonIsTheDarkOfTheDevice() {
        String css = read("/static/jobfinder.css");
        Map<String, String> light = colors(css, ":root {");
        Map<String, String> darkDevice = colors(css, ":root:not([data-theme=\"light\"]) {");
        Map<String, String> darkChosen = colors(css, ":root[data-theme=\"dark\"] {");

        assertThat(darkChosen).hasSizeGreaterThan(10).isEqualTo(darkDevice);
        assertThat(darkChosen.keySet()).containsExactlyInAnyOrderElementsOf(
                light.keySet().stream().filter(name -> !List.of("--width", "--wide").contains(name)).toList());
    }

    /** The choice wins over the device both ways, and the boxes of the forms and the scroll bars follow it. */
    @Test
    void theChoiceWinsOverTheDevice() {
        String css = read("/static/jobfinder.css").replaceAll("\\s+", " ");

        assertThat(css).containsSubsequence(":root { color-scheme: light dark;", ":root[data-theme=\"light\"] { color-scheme: light; }",
                "@media (prefers-color-scheme: dark) { :root:not([data-theme=\"light\"]) {", ":root[data-theme=\"dark\"] { color-scheme: dark;");
        assertThat(Pattern.compile("prefers-color-scheme").matcher(css).results()).hasSize(1);
    }

    /** The privacy page says what the button keeps in the browser, and that it is never sent. */
    @Test
    void thePrivacyPageSaysWhatTheButtonKeeps() {
        String script = read("/static/theme.js");
        List<String> kept = Pattern.compile("localStorage\\.\\w+\\('([^']+)'").matcher(script).results().map(found -> found.group(1)).distinct().toList();

        assertThat(kept).containsExactly("theme");
        assertThat(script).doesNotContain("document.cookie", "fetch(", "sendBeacon", "XMLHttpRequest");
        assertThat(read("/templates/privacy.html")).containsSubsequence("<h2>Cookies</h2>", "does not use a cookie", "<strong>theme</strong>", "never sent to us");
    }

    /** The other scripts start later, in the same space: a name used twice would stop the second one. */
    @Test
    void theScriptsDoNotUseTheSameNames() {
        List<String> names = files("/static").stream().filter(file -> file.endsWith(".js")).map(ThemeTest::read)
                .flatMap(script -> Pattern.compile("(?m)^(?:const|let|var|function) (\\w+)").matcher(script).results().map(found -> found.group(1)))
                .toList();

        assertThat(names).contains("themeNow", "seen").doesNotHaveDuplicates();
    }

    private String page(String template, Map<String, Object> model) {
        var request = JakartaServletWebApplication.buildApplication(new MockServletContext())
                .buildExchange(new MockHttpServletRequest(), new MockHttpServletResponse());
        return templates.process(template, new WebContext(request, Locale.ENGLISH, model));
    }

    private static SpringTemplateEngine templates() {
        ClassLoaderTemplateResolver files = new ClassLoaderTemplateResolver();
        files.setPrefix("templates/");
        files.setSuffix(".html");
        files.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(files);
        return engine;
    }

    /** The values of a list of colors, by name. */
    private static Map<String, String> colors(String css, String start) {
        int from = css.indexOf(start);
        assertThat(from).as(start).isNotNegative();
        Matcher color = Pattern.compile("(--[a-z-]+):\\s*([^;]+);").matcher(css.substring(from, css.indexOf('}', from)));
        Map<String, String> colors = new LinkedHashMap<>();
        while (color.find()) {
            colors.put(color.group(1), color.group(2));
        }
        return colors;
    }

    /** The files of a folder of the site, as addresses for read. */
    private static List<String> files(String folder) {
        try (Stream<Path> files = Files.list(Path.of(ThemeTest.class.getResource(folder).toURI()))) {
            return files.map(file -> folder + "/" + file.getFileName()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String read(String file) {
        try (InputStream in = ThemeTest.class.getResourceAsStream(file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
