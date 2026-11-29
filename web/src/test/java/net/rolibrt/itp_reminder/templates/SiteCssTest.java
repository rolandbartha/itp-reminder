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
}
