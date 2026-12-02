package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The page scripts are written in TypeScript (src/main/typescript). The build compiles them into static/js
 * (compileTypeScript in build.gradle.kts). These tests fail the build when a script that a template loads
 * is not compiled, or when a JavaScript file is put where the build no longer takes scripts from.
 */
class PageScriptsTest {

    /** A script that a template loads: th:src="@{/js/NAME.js}" */
    private static final Pattern SCRIPT_URL = Pattern.compile("@\\{/js/([\\w.-]+)\\.js}");
    /** An import or export statement: the templates load the scripts as classic scripts, which cannot have one. */
    private static final Pattern MODULE_SYNTAX = Pattern.compile("(?m)^\\s*(?:import|export)\\b|\\bexports\\.|\\brequire\\(");
    /** alert(), confirm() and prompt(), also with window. in front; not a function of another object. */
    private static final Pattern BROWSER_BOX = Pattern.compile("(?:\\bwindow\\.|(?<![\\w.]))(?:alert|confirm|prompt)\\(");
    /** A block comment, or the rest of a line after //, but not the // of a URL. */
    private static final Pattern COMMENT = Pattern.compile("(?s:/\\*.*?\\*/)|(?<!:)//.*");
    // Gradle runs the tests in the project folder (web/)
    private static final Path TYPESCRIPT_SOURCES = Path.of("src/main/typescript");
    private static final Path OLD_SCRIPT_FOLDER = Path.of("src/main/resources/static/js");

    /** The names (NAME in @{/js/NAME.js}) of the scripts that the templates load. */
    private static final Set<String> SCRIPTS = new TreeSet<>();

    @BeforeAll
    static void findTheScriptsInTheTemplates() throws IOException {
        for (Resource template : new PathMatchingResourcePatternResolver().getResources("classpath:templates/**/*.html")) {
            Matcher url = SCRIPT_URL.matcher(template.getContentAsString(StandardCharsets.UTF_8));
            while (url.find()) {
                SCRIPTS.add(url.group(1));
            }
        }
        // The shared parts load these on every page; an empty set would make the other tests pass for nothing
        assertThat(SCRIPTS).contains("theme", "ping", "confirm", "submit-on-change");
        assertThat(TYPESCRIPT_SOURCES).as("run the tests in the web folder").isDirectory();
    }

    @Test
    void everyScriptThatATemplateLoadsIsCompiledIntoStaticJs() {
        assertThat(SCRIPTS).allSatisfy(name ->
                assertThat(new ClassPathResource(compiled(name)).exists()).as(compiled(name) + " on the classpath").isTrue());
    }

    @Test
    void everyScriptThatATemplateLoadsHasATypeScriptSource() {
        assertThat(SCRIPTS).allSatisfy(name -> assertThat(TYPESCRIPT_SOURCES.resolve(name + ".ts")).exists());
    }

    @Test
    void everyTypeScriptSourceIsCompiled() throws IOException {
        List<String> sources = typeScriptSources();

        assertThat(sources).isNotEmpty();
        assertThat(sources).allSatisfy(name ->
                assertThat(new ClassPathResource(compiled(name)).exists()).as(compiled(name) + " on the classpath").isTrue());
    }

    @Test
    void theCompiledScriptsAreClassicScripts() throws IOException {
        for (String name : typeScriptSources()) {
            String script = new ClassPathResource(compiled(name)).getContentAsString(StandardCharsets.UTF_8);

            assertThat(script).as(compiled(name)).doesNotContainPattern(MODULE_SYNTAX);
        }
    }

    @Test
    void noScriptOpensABoxOfTheBrowser() throws IOException {
        for (String name : typeScriptSources()) {
            String source = Files.readString(TYPESCRIPT_SOURCES.resolve(name + ".ts"));

            // A question is a form with data-confirm: confirm.ts asks it inside the page, in the page's theme.
            // Only the code counts: a comment can name confirm().
            assertThat(COMMENT.matcher(source).replaceAll("")).as(name).doesNotContainPattern(BROWSER_BOX);
        }
    }

    @Test
    void noJavaScriptSourceIsLeftInTheResources() throws IOException {
        if (!Files.exists(OLD_SCRIPT_FOLDER)) {
            return;
        }
        try (Stream<Path> files = Files.walk(OLD_SCRIPT_FOLDER)) {
            assertThat(files.filter(file -> file.toString().endsWith(".js")))
                    .as("scripts are written in TypeScript, in " + TYPESCRIPT_SOURCES)
                    .isEmpty();
        }
    }

    /** The base names of the .ts files, without the type declarations (.d.ts), which compile to nothing. */
    private static List<String> typeScriptSources() throws IOException {
        try (Stream<Path> files = Files.list(TYPESCRIPT_SOURCES)) {
            return files.map(file -> file.getFileName().toString())
                    .filter(file -> file.endsWith(".ts") && !file.endsWith(".d.ts"))
                    .map(file -> file.substring(0, file.length() - ".ts".length()))
                    .sorted()
                    .toList();
        }
    }

    private static String compiled(String name) {
        return "static/js/" + name + ".js";
    }
}
