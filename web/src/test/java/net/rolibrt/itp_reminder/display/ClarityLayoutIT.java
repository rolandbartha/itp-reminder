package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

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
    void theClassicListsWriteEnglishDatesDayFirst() throws Exception {
        data.entry("BH 12 KLM", LocalDate.of(2025, 9, 30), 12, false);
        data.entryExpiringIn("CJ 45 DOR", 4, false);
        String due = LocalDate.now().plusDays(4).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH));

        String list = page(get("/entries").with(admin()).cookie(CLASSIC));
        String home = page(get("/home").with(admin()).cookie(CLASSIC));

        // The inspection date and the expiry, as the date fields (dd/mm/yyyy): not "September 30, 2025"
        assertThat(list).contains("<span>30 September 2025</span>", "<span>30 September 2026</span>",
                "<span>" + due + "</span>");
        assertThat(home).contains("<span>" + due + "</span>");
        assertThat(List.of(list, home)).allSatisfy(html ->
                assertThat(html).doesNotContainPattern("[A-Z][a-z]+ \\d{1,2}, \\d{4}"));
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
    void theNewVehicleListHasASearchBoxAndStatusChips() throws Exception {
        data.entryExpiringIn("SOON", 4, false);
        data.entryExpiringIn("OLD", -10, true);
        data.entryExpiringIn("LATER", 90, false);

        String clarity = page(get("/entries/search").param("status", "expiring").with(admin()));

        assertThat(clarity)
                .contains("class=\"clarity-search\"", "name=\"query\"", "id=\"selection-bar\"", "data-select-all",
                        "1–1 of 1", "3 vehicles", "/js/lists-")
                .containsPattern("<a class=\"chip active\"[^>]*status=expiring[^>]*>\\s*<span>Expiring</span>\\s*<span class=\"chip-count\">1</span>")
                .containsPattern("<span>Expired</span>\\s*<span class=\"chip-count\">1</span>")
                .containsPattern("<span>Valid</span>\\s*<span class=\"chip-count\">1</span>")
                .contains("SOON").doesNotContain(">OLD<", ">LATER<");
    }

    @Test
    void everyRowOfTheNewListsHasAnEditAndADeleteButton() throws Exception {
        DataEntry vehicle = data.entryExpiringIn("SOON", 4, false);
        WebUser maria = data.user("maria", Role.MODERATOR);

        assertRowButtons(page(get("/home").with(admin())), "/entries", vehicle.getId(), "SOON", "Delete this vehicle?");
        assertRowButtons(page(get("/entries").with(admin())), "/entries", vehicle.getId(), "SOON", "Are you sure");
        assertRowButtons(page(get("/users").with(admin())), "/users", maria.getId(), "maria", "Are you sure");
    }

    /** Both buttons are in the row itself, not in a menu. They name their row, and Delete asks first. */
    private static void assertRowButtons(String html, String path, Long id, String name, String question) {
        assertThat(html)
                .containsPattern("<a href=\"" + path + "/edit/" + id + "\" class=\"btn [^\"]*\"" + label("Edit", name))
                // Only the hidden CSRF field is between the form and its button
                .containsPattern("<form action=\"" + path + "/delete/" + id + "\" method=\"post\" data-confirm=\"" + Pattern.quote(question)
                        + "[^\"]*\" data-confirm-item=\"" + name + "\">\\s*(?:<input type=\"hidden\"[^>]*>\\s*)?<button type=\"submit\" class=\"btn [^\"]*\"" + label("Delete", name))
                .contains("class=\"table-responsive fixed-actions\"")
                .doesNotContain("bi-three-dots-vertical");
    }

    /** The rest of a row button: its name for a screen reader starts with the visible text. */
    private static String label(String text, String name) {
        String label = Pattern.quote(text + ": " + name);
        return " title=\"" + label + "\" aria-label=\"" + label + "\">\\s*<i [^>]*></i>\\s*<span class=\"d-none d-(?:lg|xl)-inline\">" + text + "</span>";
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
    void theClassicDeleteFormsNameWhatTheyDelete() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);
        data.user("maria", Role.MODERATOR);

        for (String path : List.of("/home", "/entries")) {
            assertThat(page(get(path).with(admin()).cookie(CLASSIC))).as(path)
                    .containsPattern("data-confirm=\"Are you sure you want to delete this entry\\?\"\\s+data-confirm-item=\"BH 12 KLM\"");
        }
        assertThat(page(get("/users").with(admin()).cookie(CLASSIC)))
                .containsPattern("data-confirm=\"Are you sure you want to delete this user\\?\"\\s+data-confirm-item=\"maria\"");
    }

    @ParameterizedTest
    @CsvSource({"en, Cancel", "ro, Anulează", "hu, Mégse"})
    void theQuestionOpensInThePageInThePageLanguage(String lang, String cancel) throws Exception {
        for (String design : List.of("clarity", "classic")) {
            String home = page(get("/home").with(admin()).cookie(new Cookie("lang", lang), new Cookie("design", design)));

            assertThat(home).as(design).containsOnlyOnce("id=\"confirm-dialog\"").containsOnlyOnce("data-confirm-yes")
                    .contains("data-bs-dismiss=\"modal\">" + cancel + "</button>");
            // With the class "fade" Bootstrap ignores Cancel while the dialog opens
            assertThat(home).as(design).contains("id=\"confirm-dialog\" class=\"modal\"");
            // confirm.js looks for the dialog when it loads
            assertThat(home.indexOf("id=\"confirm-dialog\"")).isLessThan(home.indexOf("/js/confirm-"));
        }
    }

    @Test
    void deleteAsksAConfirmationInThePageLanguage() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        String home = page(get("/home").with(admin()).cookie(new Cookie("lang", "hu")));

        assertThat(home).contains("data-confirm=\"Törlöd ezt a járművet?\"", "/js/confirm-");
    }
}
