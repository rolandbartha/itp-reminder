package net.rolibrt.itp_reminder.display;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "http://itp.example/entries?page=2&sortBy=tag | /entries?page=2&sortBy=tag",
            "https://ITP.example:8443/users                | /users",
            "http://itp.example/x%20y?q=a%26b              | /x%20y?q=a%26b",
            "/entries/edit/7                               | /entries/edit/7"})
    void aRefererOnThisSiteGivesItsPathAndQuery(String referer, String path) {
        assertThat(LocalRedirect.fromReferer(referer, "itp.example")).contains(path);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"https://evil.example/entries", "//evil.example/entries", "http://itp.example.evil.example/",
            "http://itp.example", "javascript:alert(1)", "ftp://itp.example/entries", "http://itp.example/\\evil",
            "not a url", "entries"})
    void anyOtherRefererGivesNothing(String referer) {
        assertThat(LocalRedirect.fromReferer(referer, "itp.example")).isEmpty();
    }
}
