package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.webjars.WebJarVersionLocator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Reads the Thymeleaf templates as text: which libraries they load and which icons they use. */
class TemplateAssetsTest {

    private static final String FRAGMENTS = "fragments.html";
    private static final String LAYOUT = "layout.html";
    /** Templates that only hold fragments for pages; a controller never returns them. */
    private static final Set<String> FRAGMENT_FILES = Set.of(FRAGMENTS, LAYOUT, "entries/form.html", "users/form.html");
    private static final Pattern ICON_CLASS = Pattern.compile("\\bbi-[a-z0-9]+(?:-[a-z0-9]+)*");

    /** Template name (relative to templates/) → content. */
    private static final Map<String, String> TEMPLATES = new LinkedHashMap<>();

    @BeforeAll
    static void readTemplates() throws IOException {
        Resource root = new PathMatchingResourcePatternResolver().getResource("classpath:templates/");
        String rootUrl = root.getURL().toString();
        for (Resource template : new PathMatchingResourcePatternResolver().getResources("classpath:templates/**/*.html")) {
            TEMPLATES.put(template.getURL().toString().substring(rootUrl.length()), template.getContentAsString(StandardCharsets.UTF_8));
        }
        assertThat(TEMPLATES).containsKeys(FRAGMENTS, LAYOUT, "home.html", "login.html");
    }

    private static Map<String, String> pages() {
        Map<String, String> pages = new LinkedHashMap<>(TEMPLATES);
        pages.keySet().removeAll(FRAGMENT_FILES);
        return pages;
    }

    @Test
    void noTemplateLoadsBootstrapFromACdn() {
        TEMPLATES.forEach((name, html) ->
                assertThat(html).as(name).doesNotContainPattern("cdn\\.jsdelivr\\.net/npm/bootstrap(-icons)?@"));
    }

    @Test
    void everyPageUsesTheLayout() {
        pages().forEach((name, html) -> {
            assertThat(html).as(name).containsOnlyOnce("th:replace=\"~{layout :: page(");
            assertThat(html).as(name).contains("title=~{::title}", "content=~{");
            // The layout adds these; a page must not add them a second time
            assertThat(html).as(name).doesNotContain("~{fragments :: head-links}", "~{fragments :: footer}",
                    "~{fragments :: header}", "th:data-bs-theme", "bootstrap.bundle");
        });
    }

    @Test
    void theLayoutHasTheSharedFrame() {
        String layout = TEMPLATES.get(LAYOUT);

        assertThat(layout).containsOnlyOnce("~{fragments :: head-links}")
                .containsOnlyOnce("~{fragments :: header}")
                .containsOnlyOnce("~{fragments :: footer}")
                .contains("th:lang=\"${#locale.language}\"",
                        "th:data-bs-theme=\"${display.colorMode()}\"",
                        "th:data-theme-preference=\"${display.effectiveTheme().value()}\"",
                        "<body th:class=\"${display.bodyClass()}\">");
    }

    @Test
    void onlyTheSharedFooterLoadsTheBootstrapScript() {
        assertThat(TEMPLATES.get(FRAGMENTS)).containsOnlyOnce("bootstrap.bundle.min.js");
        TEMPLATES.forEach((name, html) -> {
            if (!name.equals(FRAGMENTS)) {
                assertThat(html).as(name).doesNotContain("bootstrap.bundle");
            }
        });
    }

    @Test
    void theThemeScriptRunsBeforeTheStylesheets() {
        String fragments = TEMPLATES.get(FRAGMENTS);
        String headLinks = fragments.substring(fragments.indexOf("th:fragment=\"head-links\""));

        assertThat(headLinks.indexOf("@{/js/theme.js}")).isPositive().isLessThan(headLinks.indexOf("rel=\"stylesheet\""));
    }

    @Test
    void theClarityStylesComeAfterTheSiteStyles() {
        String fragments = TEMPLATES.get(FRAGMENTS);

        assertThat(fragments.indexOf("@{/css/clarity.css}")).isGreaterThan(fragments.indexOf("@{/css/style.css}"));
    }

    @Test
    void everyTableHasABoxThatScrollsOnNarrowScreens() {
        TEMPLATES.forEach((name, html) -> {
            int tables = html.split("<table", -1).length - 1;
            int boxes = html.split("class=\"table-responsive", -1).length - 1;
            assertThat(boxes).as(name).isGreaterThanOrEqualTo(tables);
        });
    }

    @Test
    void noTemplateHasAPlaceholderIntegrityAttribute() {
        TEMPLATES.forEach((name, html) -> assertThat(html).as(name).doesNotContain("integrity=\"...\""));
    }

    @Test
    void everyIconInTheTemplatesExistsInBootstrapIcons() throws IOException {
        String iconCss = webJarFile("bootstrap-icons", "font/bootstrap-icons.css");
        Set<String> icons = new TreeSet<>();
        TEMPLATES.values().forEach(html -> {
            Matcher icon = ICON_CLASS.matcher(html);
            while (icon.find()) {
                icons.add(icon.group());
            }
        });

        assertThat(icons).isNotEmpty();
        assertThat(icons).allSatisfy(icon -> assertThat(iconCss).contains("." + icon + "::before"));
    }

    private static String webJarFile(String webJar, String path) throws IOException {
        String fullPath = new WebJarVersionLocator().fullPath(webJar, path);
        assertThat(fullPath).as(webJar + "/" + path).isNotNull();
        try (InputStream in = TemplateAssetsTest.class.getClassLoader().getResourceAsStream(fullPath)) {
            assertThat(in).as(fullPath).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
