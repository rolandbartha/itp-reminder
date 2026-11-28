package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the new design changes in the pages, and that the classic design keeps the old markup. */
class ClarityLayoutIT extends IntegrationTest {

    private static final Cookie CLASSIC = new Cookie("design", "classic");

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Accept-Language", "en"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private RequestPostProcessor admin() {
        return loggedInAs(data.admin());
    }

    @Test
    void theNewHeaderMarksTheCurrentPageAndFoldsOnSmallScreens() throws Exception {
        String entries = page(get("/entries").with(admin()));

        assertThat(entries)
                .contains("clarity-header", "navbar-toggler", "id=\"main-menu\"", "Log out", "clarity-footer")
                .containsPattern("<a class=\"nav-link active\" href=\"/entries\"[^>]*aria-current=\"page\">Vehicles</a>")
                .doesNotContain("images/logo");
    }

    @Test
    void theClassicHeaderAndFooterAreTheOriginalOnes() throws Exception {
        String entries = page(get("/entries").with(admin()).cookie(CLASSIC));

        assertThat(entries)
                .contains("images/logo", "Data Entries", "Welcome,", "class=\"bg-light border-top py-3 mt-5\"")
                .doesNotContain("clarity-header", "clarity-footer");
    }

    @Test
    void theNewVehicleListShowsDaysLeftInsteadOfStatus() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        String clarity = page(get("/entries").with(admin()));
        String classic = page(get("/entries").with(admin()).cookie(CLASSIC));

        assertThat(clarity).contains(">Days left<", "days-pill tone-warn", "4 days").doesNotContain(">Status<");
        assertThat(classic).contains(">Status<", "badge bg-warning").doesNotContain("Days left", "days-pill");
    }

    @Test
    void everyTableScrollsInsideItsOwnBox() throws Exception {
        for (String url : new String[]{"/home", "/entries", "/users", "/admin/settings"}) {
            String html = page(get(url).with(admin()));

            assertThat(html).as(url).contains("<div class=\"table-responsive");
        }
    }

    @Test
    void theNewLoginShowsTheBrandAndSignIn() throws Exception {
        assertThat(page(get("/login"))).contains("clarity-logo", ">Sign in</h1>");
        assertThat(page(get("/login").cookie(CLASSIC))).contains(">Login</h2>").doesNotContain("clarity-logo");
    }

    @Test
    void theNewSettingsPageNamesAndExplainsEachSetting() throws Exception {
        String clarity = page(get("/admin/settings").with(admin()));
        String classic = page(get("/admin/settings").with(admin()).cookie(CLASSIC));

        assertThat(clarity).contains("Account lock (minutes)", "Reminder window (days)",
                "Vehicles show on Home this many days before they expire.", "for=\"setting-reminder_days\"");
        assertThat(classic).contains(">reminder_days<").doesNotContain("Reminder window (days)");
    }

    @Test
    void theVehicleFormsGroupTheDurationButtons() throws Exception {
        String add = page(get("/entries/add").with(loggedInAs(data.user("maria", Role.MODERATOR))));

        assertThat(add).contains("class=\"duration-presets\"", "class=\"form-control plate\"");
    }

    @Test
    void deleteAsksAConfirmationInThePageLanguage() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        String home = page(get("/home").with(admin()).cookie(new Cookie("lang", "hu")));

        assertThat(home).contains("data-confirm=\"Törlöd ezt a járművet?\"", "/js/confirm-");
    }
}
