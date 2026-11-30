package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Year;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the new design changes in the pages, and that the classic design keeps the old markup. */
class ClarityLayoutIT extends IntegrationTest {

    private static final Cookie CLASSIC = new Cookie("design", "classic");

    @Autowired
    private WebUserRepository users;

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
    void theFooterShowsTheCurrentYearInBothDesigns() throws Exception {
        String copyright = "© " + Year.now().getValue() + " Roland-Mark Bartha. All rights reserved.";

        List<String> pages = List.of(page(get("/home").with(admin())), page(get("/home").with(admin()).cookie(CLASSIC)),
                page(get("/login")), page(get("/login").cookie(CLASSIC)));

        assertThat(pages).allSatisfy(html -> assertThat(html).contains(copyright));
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
        for (String url : new String[]{"/home", "/entries", "/users"}) {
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
                "Vehicles show on Home this many days plus one before they expire (for example 10 → 11 days).",
                "for=\"setting-reminder_days\"");
        assertThat(classic).contains(">reminder_days<").doesNotContain("Reminder window (days)");
    }

    @Test
    void theNewVehicleFormHasTwoColumnsAndAnExpiryHint() throws Exception {
        String clarity = page(get("/entries/add").with(loggedInAs(data.user("maria", Role.MODERATOR))));
        String classic = page(get("/entries/add").with(loggedInAs(data.user("ion", Role.MODERATOR))).cookie(CLASSIC));

        assertThat(clarity).contains("class=\"form-card form-grid\"", "class=\"duration-presets form-wide\"",
                "class=\"form-control plate\"", "id=\"expiry-hint\"", "data-template=\"Expires on {date}\"",
                "data-months=\"36\"", "/js/vehicle-form-");
        assertThat(classic).doesNotContain("expiry-hint", "Shown as a note icon").contains("style=\"max-width: 500px;\"");
    }

    @Test
    void theNewVehicleListHasASearchBoxStatusChipsAndRowMenus() throws Exception {
        data.entryExpiringIn("SOON", 4, false);
        data.entryExpiringIn("OLD", -10, true);
        data.entryExpiringIn("LATER", 90, false);

        String clarity = page(get("/entries/search").param("status", "expiring").with(admin()));

        assertThat(clarity)
                .contains("class=\"clarity-search\"", "name=\"query\"", "id=\"selection-bar\"", "data-select-all",
                        "data-bs-popper-config", "1–1 of 1", "3 vehicles", "/js/lists-")
                .containsPattern("<a class=\"chip active\"[^>]*status=expiring[^>]*>\\s*<span>Expiring</span>\\s*<span class=\"chip-count\">1</span>")
                .containsPattern("<span>Expired</span>\\s*<span class=\"chip-count\">1</span>")
                .containsPattern("<span>Valid</span>\\s*<span class=\"chip-count\">1</span>")
                .contains("SOON").doesNotContain(">OLD<", ">LATER<");
    }

    @Test
    void theClassicVehicleListKeepsItsOldFilters() throws Exception {
        String classic = page(get("/entries").with(admin()).cookie(CLASSIC));

        assertThat(classic).contains("Export Selected", "name=\"phone\"", "name=\"tag\"", "class=\"pagination")
                .doesNotContain("clarity-search", "selection-bar");
    }

    @Test
    void theNewUsersListShowsOneStatusPerUser() throws Exception {
        WebUser locked = data.user("ion", Role.MODERATOR);
        locked.setLocked(true);
        WebUser closed = data.user("vlad", Role.MODERATOR);
        closed.setClosed(true);
        closed.setLocked(true);
        users.saveAll(List.of(locked, closed));

        String clarity = page(get("/users").with(admin()));

        assertThat(clarity).contains("ion@example.test", "1–3 of 3", "sortBy=locked")
                .containsPattern("ion</div>[\\s\\S]*?badge bg-warning\">Locked<")
                .containsPattern("vlad</div>[\\s\\S]*?badge bg-secondary\">Closed<");
        assertThat(clarity.split("badge bg-secondary\">Closed<", -1)).hasSize(2);
    }

    @Test
    void theNewSettingsPageIsACardWithoutATable() throws Exception {
        String clarity = page(get("/admin/settings").with(admin()));

        assertThat(clarity).contains("class=\"settings-field\"", "id=\"setting-reminder_days\"").doesNotContain("<table");
    }

    @Test
    void deleteAsksAConfirmationInThePageLanguage() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        String home = page(get("/home").with(admin()).cookie(new Cookie("lang", "hu")));

        assertThat(home).contains("data-confirm=\"Törlöd ezt a járművet?\"", "/js/confirm-");
    }
}
