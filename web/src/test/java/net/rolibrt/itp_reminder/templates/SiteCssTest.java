package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** The site stylesheet, shared by both designs. */
class SiteCssTest {

    @Test
    void theScrollbarSpaceIsKeptSoLongPagesDoNotMoveTheContent() throws IOException {
        String css = new ClassPathResource("static/css/style.css").getContentAsString(StandardCharsets.UTF_8);

        assertThat(css).containsPattern("html \\{\\s*scrollbar-gutter: stable;");
    }

    @Test
    void aLongPlateOnTheImportProblemsPageHasAMaximumWidth() throws IOException {
        String css = new ClassPathResource("static/css/style.css").getContentAsString(StandardCharsets.UTF_8);

        // With text-truncate on the span, a longer plate ends with "…" (import-problems.html)
        assertThat(css).containsPattern("\\.import-plate \\{\\s*max-width: \\d+rem;");
    }

    @Test
    void theImportFileFieldCanBeNarrowerThanItsContentSoItFitsAPhone() throws IOException {
        String css = new ClassPathResource("static/css/style.css").getContentAsString(StandardCharsets.UTF_8);

        // A flex item is at least as wide as its content (the file button and "No file chosen") without it
        assertThat(css).containsPattern("\\.import-file \\{\\s*min-width: 0;");
    }
}
