package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** clarity.css takes every size from its tokens, so a size is changed in one place. */
class ClarityCssTest {

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern SIZE = Pattern.compile("(?<![\\w.#-])(\\d*\\.?\\d+)(px|rem|em)\\b");
    private static final Pattern TOKEN_DEFINITION = Pattern.compile("^\\s*--c-[a-z0-9-]+\\s*:");

    private static String css;

    @BeforeAll
    static void readCss() throws IOException {
        css = COMMENT.matcher(new ClassPathResource("static/css/clarity.css").getContentAsString(StandardCharsets.UTF_8))
                .replaceAll("");
    }

    @Test
    void sizesComeFromTokens() {
        List<String> literals = new ArrayList<>();
        int number = 0;
        for (String line : css.split("\n")) {
            number++;
            // Token definitions hold the values; media queries cannot use custom properties.
            if (TOKEN_DEFINITION.matcher(line).find() || line.contains("@media")) {
                continue;
            }
            // The inner card radius is one pixel less than the card radius.
            String checked = line.replace("calc(var(--c-radius-lg) - 1px)", "");
            Matcher size = SIZE.matcher(checked);
            while (size.find()) {
                literals.add(number + ": " + line.trim());
            }
        }

        assertThat(literals).as("literal sizes outside the tokens").isEmpty();
    }

    @Test
    void everyTokenThatIsUsedIsDefined() {
        Matcher used = Pattern.compile("var\\((--c-[a-z0-9-]+)\\)").matcher(css);
        while (used.find()) {
            assertThat(css).as(used.group(1)).containsPattern(Pattern.quote(used.group(1)) + "\\s*:");
        }
    }
}
