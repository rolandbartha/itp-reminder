package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** clarity.css takes every size from its tokens, so a size is changed in one place. */
class ClarityCssTest {

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    /** A number with a length unit, also negative (-1px) and in capitals (1PX). */
    private static final Pattern SIZE = Pattern.compile("(?<![\\w.#])-?\\d*\\.?\\d+(px|rem|em|vh|vw|pt|ch)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TOKEN_DEFINITION = Pattern.compile("^\\s*(--c-[a-z0-9-]+)\\s*:");
    private static final Pattern TOKEN_USE = Pattern.compile("var\\((--c-[a-z0-9-]+)[,)]");
    /** The media query condition; custom properties do not work there, so breakpoints stay literal. */
    private static final Pattern MEDIA_CONDITION = Pattern.compile("@media[^{]*");
    /** The block that defines the tokens: the first rule for .ui-clarity alone. */
    private static final String TOKEN_BLOCK_START = ".ui-clarity {";

    /** clarity.css without comments; each comment keeps its line breaks, so line numbers stay right. */
    private static List<String> lines;
    private static String tokenBlock;

    @BeforeAll
    static void readCss() throws IOException {
        // A Windows checkout can have CRLF line ends
        String css = new ClassPathResource("static/css/clarity.css").getContentAsString(StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
        String code = COMMENT.matcher(css).replaceAll(comment -> comment.group().replaceAll("[^\n]", ""));
        lines = List.of(code.split("\n", -1));
        int start = code.indexOf("\n" + TOKEN_BLOCK_START + "\n");
        assertThat(start).as("the token block").isNotNegative();
        tokenBlock = code.substring(start, code.indexOf("\n}", start));
    }

    @Test
    void sizesComeFromTokens() {
        List<String> literals = new ArrayList<>();
        boolean inTokenBlock = false;
        for (int number = 1; number <= lines.size(); number++) {
            String line = lines.get(number - 1);
            if (line.equals(TOKEN_BLOCK_START)) {
                inTokenBlock = true;
            } else if (inTokenBlock && line.startsWith("}")) {
                inTokenBlock = false;
            }
            // Only the token block holds values; a rule that sets a token again is checked like any rule.
            if (inTokenBlock && TOKEN_DEFINITION.matcher(line).find()) {
                continue;
            }
            if (SIZE.matcher(MEDIA_CONDITION.matcher(line).replaceAll("")).find()) {
                literals.add(number + ": " + line.trim());
            }
        }

        assertThat(literals).as("literal sizes outside the token block").isEmpty();
    }

    @Test
    void everyTokenThatIsUsedIsDefinedInTheTokenBlock() {
        Set<String> defined = definitions(tokenBlock);
        Set<String> undefined = new TreeSet<>();
        lines.forEach(line -> {
            Matcher used = TOKEN_USE.matcher(line);
            while (used.find()) {
                if (!defined.contains(used.group(1))) {
                    undefined.add(used.group(1));
                }
            }
        });

        assertThat(undefined).as("tokens used but not defined in the token block").isEmpty();
    }

    @Test
    void everyTokenIsUsed() {
        String css = String.join("\n", lines);
        Set<String> unused = new TreeSet<>(definitions(tokenBlock));
        unused.removeIf(token -> Pattern.compile("var\\(" + Pattern.quote(token) + "[,)]").matcher(css).find());

        assertThat(unused).as("tokens that no rule uses").isEmpty();
    }

    @Test
    void theCheckFindsLiteralSizes() {
        assertThat(List.of("margin-top: -1px;", "padding: 0 0.5rem;", "font-size: 13PX;", "height: 100vh;",
                "transform: translateY(-2px);"))
                .allMatch(line -> SIZE.matcher(line).find());
        assertThat(List.of("gap: var(--c-space-8);", "color: #1E232A;", "line-height: 1.15;", "width: 100%;",
                "padding: var(--c-space-4) var(--c-space-10);"))
                .noneMatch(line -> SIZE.matcher(line).find());
    }

    private static Set<String> definitions(String block) {
        Set<String> names = new TreeSet<>();
        block.lines().forEach(line -> {
            Matcher definition = TOKEN_DEFINITION.matcher(line);
            if (definition.find()) {
                names.add(definition.group(1));
            }
        });
        return names;
    }
}
