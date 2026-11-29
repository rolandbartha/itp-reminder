package net.rolibrt.itp_reminder.display;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class LocalRedirectTest {

    @ParameterizedTest
    @ValueSource(strings = {"/", "/home", "/entries?page=2&sortBy=tag", "/entries/edit/7", "/x{y}"})
    void pathsOnThisSiteAreKept(String path) {
        assertThat(LocalRedirect.path(path)).isEqualTo(path);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"//evil.example", "https://evil.example", "/\\evil.example", "\\\\evil.example",
            "evil.example", "javascript:alert(1)", "/home\r\nSet-Cookie: a=b", "/ home"})
    void anythingElseBecomesTheHomePath(String target) {
        assertThat(LocalRedirect.path(target)).isEqualTo("/");
    }
}
