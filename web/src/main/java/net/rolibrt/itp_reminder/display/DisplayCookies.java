package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.rolibrt.itp_reminder.components.AppVariables;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.time.Duration;
import java.util.Optional;

/**
 * Stores the theme and the design in cookies, so they stay in this browser and the server can draw
 * the page in the right look at once. The language cookie belongs to the LocaleResolver (LocaleConfig).
 */
@Component
public class DisplayCookies {

    static final String THEME = "theme";
    static final String DESIGN = "design";
    static final Duration MAX_AGE = Duration.ofDays(365);

    private final boolean secure;

    public DisplayCookies(AppVariables appVariables) {
        this.secure = appVariables.isProduction();
    }

    /** The preferences from the cookies; the default for each missing or unknown value. */
    public DisplayPreferences read(HttpServletRequest request) {
        Theme theme = value(request, THEME).flatMap(Theme::parse).orElse(DisplayPreferences.DEFAULT.theme());
        Design design = value(request, DESIGN).flatMap(Design::parse).orElse(DisplayPreferences.DEFAULT.design());
        return new DisplayPreferences(theme, design);
    }

    public void write(HttpServletResponse response, Theme theme) {
        add(response, THEME, theme.value());
    }

    public void write(HttpServletResponse response, Design design) {
        add(response, DESIGN, design.value());
    }

    private void add(HttpServletResponse response, String name, String value) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .path("/")
                .maxAge(MAX_AGE)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static Optional<String> value(HttpServletRequest request, String name) {
        return Optional.ofNullable(WebUtils.getCookie(request, name)).map(Cookie::getValue);
    }
}
