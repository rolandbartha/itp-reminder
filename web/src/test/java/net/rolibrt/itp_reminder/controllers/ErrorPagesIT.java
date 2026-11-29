package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Error pages, through the real server: MockMvc does not forward errors to /error the way the
 * servlet container does.
 */
class ErrorPagesIT extends IntegrationTest {

    private static final Pattern CSRF_FIELD = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Pattern SESSION_COOKIE = Pattern.compile("JSESSIONID=[^;]+");
    private static final String HASHED_BOOTSTRAP_CSS = "/webjars/bootstrap/[^\"]+/css/bootstrap\\.min-[0-9a-f]{32}\\.css";

    private static String sessionCookie(HttpResponse<String> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .map(SESSION_COOKIE::matcher)
                .filter(Matcher::find)
                .map(Matcher::group)
                .findFirst().orElseThrow(() -> new AssertionError("No session cookie in " + response.headers()));
    }

    private static String form(String... namesAndValues) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            body.append(i == 0 ? "" : "&")
                    .append(namesAndValues[i]).append('=')
                    .append(URLEncoder.encode(namesAndValues[i + 1], StandardCharsets.UTF_8));
        }
        return body.toString();
    }

    /** Logs in with the login form, like a browser, and returns the session cookie. */
    private String logIn(String username, String password) throws IOException, InterruptedException {
        HttpResponse<String> loginPage = send(request("/login"));
        Matcher csrf = CSRF_FIELD.matcher(loginPage.body());
        assertThat(csrf.find()).as("CSRF field on the login page").isTrue();

        HttpResponse<String> login = send(request("/login")
                .header("Cookie", sessionCookie(loginPage))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(
                        form("username", username, "password", password, "_csrf", csrf.group(1)))));
        assertThat(login.headers().firstValue("Location")).hasValueSatisfying(location ->
                assertThat(location).endsWith("/home"));
        return sessionCookie(login);
    }

    private HttpResponse<String> open(String path, String session) throws IOException, InterruptedException {
        return send(request(path).header("Cookie", session));
    }

    @Test
    void anUnknownPageShowsTheNotFoundPage() throws Exception {
        HttpResponse<String> response = open("/no-such-page", logIn(TestData.ADMIN, TestData.ADMIN_PASSWORD));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("Page Not Found")
                // The language and theme menus return to the page that failed
                .contains("name=\"returnTo\" value=\"/no-such-page\"")
                // ResourceUrlEncodingFilter also runs for error dispatches
                .containsPattern(HASHED_BOOTSTRAP_CSS);
    }

    @Test
    void aForbiddenPageShowsTheAccessDeniedPage() throws Exception {
        data.user("maria", Role.MODERATOR);

        HttpResponse<String> response = open("/users", logIn("maria", TestData.PASSWORD));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("Access Denied")
                // Spring Security forwards to this page inside its filter chain
                .containsPattern(HASHED_BOOTSTRAP_CSS);
    }

    @Test
    void aBadRequestShowsTheGeneralErrorPageWithTheStatus() throws Exception {
        HttpResponse<String> response = open("/entries/edit/not-a-number", logIn(TestData.ADMIN, TestData.ADMIN_PASSWORD));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Something Went Wrong", "(error 400)");
    }

    @Test
    void theLockedPageDoesNotTellHowLongTheLockLasts() throws Exception {
        HttpResponse<String> response = send(request("/error/account-locked"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("Account Locked").doesNotContainIgnoringCase("minute");
    }

    @Test
    void thePagesAfterTheSessionEndedHaveNoHeader() throws Exception {
        String session = logIn(TestData.ADMIN, TestData.ADMIN_PASSWORD);
        for (String design : List.of("clarity", "classic")) {
            // The header has a <nav> in both designs
            assertThat(open("/no-such-page", session + "; design=" + design).body()).as(design).contains("<nav");
            for (String page : List.of("/error/account-locked", "/error/account-closed")) {
                HttpResponse<String> response = send(request(page).header("Cookie", "design=" + design));

                assertThat(response.statusCode()).as(page).isEqualTo(200);
                assertThat(response.body()).as(page + " " + design).doesNotContain("<nav", "<header");
            }
        }
    }
}
