package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.components.AppVariables;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class DisplayCookiesTest {

    private static DisplayCookies cookies(boolean production) {
        AppVariables appVariables = Mockito.mock(AppVariables.class);
        Mockito.when(appVariables.isProduction()).thenReturn(production);
        return new DisplayCookies(appVariables);
    }

    private static MockHttpServletRequest requestWith(Cookie... cookies) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookies);
        return request;
    }

    @Test
    void withoutCookiesTheDefaultsApply() {
        assertThat(cookies(false).read(new MockHttpServletRequest())).isEqualTo(DisplayPreferences.DEFAULT);
    }

    @Test
    void theCookiesGiveThePreferences() {
        DisplayPreferences preferences = cookies(false)
                .read(requestWith(new Cookie("theme", "dark"), new Cookie("design", "classic")));

        assertThat(preferences).isEqualTo(new DisplayPreferences(Theme.DARK, Design.CLASSIC));
    }

    @Test
    void anUnknownCookieValueGivesTheDefaultForThatValueOnly() {
        DisplayPreferences preferences = cookies(false)
                .read(requestWith(new Cookie("theme", "purple"), new Cookie("design", "classic")));

        assertThat(preferences).isEqualTo(new DisplayPreferences(Theme.SYSTEM, Design.CLASSIC));
    }

    @Test
    void choicesAreKeptForAYearForTheWholeSite() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies(false).write(response, Theme.DARK);
        cookies(false).write(response, Design.CLASSIC);

        assertThat(response.getHeaders("Set-Cookie")).containsExactly(
                "theme=dark; Path=/; Max-Age=31536000; Expires=" + expires(response, 0) + "; HttpOnly; SameSite=Lax",
                "design=classic; Path=/; Max-Age=31536000; Expires=" + expires(response, 1) + "; HttpOnly; SameSite=Lax");
    }

    @Test
    void inProductionTheCookiesAreHttpsOnly() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies(true).write(response, Theme.LIGHT);

        assertThat(response.getHeader("Set-Cookie")).contains("; Secure");
    }

    /** The Expires part depends on the clock, so the test reads it from the header. */
    private static String expires(MockHttpServletResponse response, int index) {
        String header = response.getHeaders("Set-Cookie").get(index);
        return header.replaceAll(".*Expires=([^;]+);.*", "$1");
    }
}
