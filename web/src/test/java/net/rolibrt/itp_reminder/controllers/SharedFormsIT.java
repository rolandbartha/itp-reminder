package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The add and edit pages share one form per kind; the differences between them stay as before. */
class SharedFormsIT extends IntegrationTest {

    private static final String[] VEHICLE_ASSETS = {"/js/vehicle-form-", "/js/phone-", "intlTelInput.min.js"};

    private String page(MockHttpServletRequestBuilder request, String design) throws Exception {
        String html = mvc.perform(request.with(loggedInAs(data.admin())).cookie(new Cookie("design", design)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // A fragment name that is also an element name would select that element too (a second <head>)
        assertThat(html).containsOnlyOnce("<head>").containsOnlyOnce("<title>").containsOnlyOnce("<main");
        // The handlers are in the scripts now; only the form is checked, not the shared header
        assertThat(main(html)).doesNotContain("onclick=", "oninput=");
        return html;
    }

    private static String main(String html) {
        return html.substring(html.indexOf("<main"), html.indexOf("</main>"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theAddVehiclePageHasAnExamplePlateAndARequiredDate(String design) throws Exception {
        String add = page(get("/entries/add"), design);

        assertThat(add)
                .contains("action=\"/entries/add\"", "placeholder=\"BH01ABC\"", "id=\"phone\"", "data-months=\"36\"")
                .contains(VEHICLE_ASSETS)
                .containsPattern("id=\"date\"[^>]*required")
                // Most vehicles are added on the day of their inspection
                .containsPattern("id=\"date\"[^>]*value=\"" + LocalDate.now() + "\"")
                .doesNotContain("id=\"reminded\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void onlyTheDateOfTheVehicleFormHasATodayButton(String design) throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", LocalDate.of(2025, 12, 2), 12, false);

        assertThat(page(get("/entries/add"), design)).containsPattern("id=\"date\"[^>]*data-today-button");
        assertThat(page(get("/entries/edit/" + entry.getId()), design)).containsPattern("id=\"date\"[^>]*data-today-button");
        // The date filters of the list stay as they are
        assertThat(page(get("/entries"), design)).contains("type=\"date\"").doesNotContain("data-today-button");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "ro", "hu"})
    void theDatePickerTextsAreInThePageLanguage(String lang) throws Exception {
        String add = mvc.perform(get("/entries/add").with(loggedInAs(data.admin())).cookie(new Cookie("lang", lang)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        String today = switch (lang) {
            case "ro" -> "Azi";
            case "hu" -> "Ma";
            default -> "Today";
        };
        assertThat(add).contains("data-date-today=\"" + today + "\"", "/js/date-picker-")
                // The example date is filled in by the script, in the page's format
                .containsPattern("data-date-invalid=\"[^\"]*\\{example\\}[^\"]*\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theEditVehiclePageHasTheRemindedSwitch(String design) throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", LocalDate.of(2025, 12, 2), 12, true);

        String edit = page(get("/entries/edit/" + entry.getId()), design);

        assertThat(edit)
                .contains("action=\"/entries/edit/" + entry.getId() + "\"", "value=\"BH 12 KLM\"", "value=\"2025-12-02\"")
                .contains(VEHICLE_ASSETS)
                .containsPattern("id=\"reminded\"[^>]*checked")
                .doesNotContainPattern("id=\"tag\"[^>]*placeholder")
                // The server keeps the stored date when none is sent, so an empty date cannot mean "clear"
                .containsPattern("id=\"date\"[^>]*required");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theAddUserPageRequiresAPassword(String design) throws Exception {
        String add = page(get("/users/add"), design);

        assertThat(add)
                .contains("action=\"/users/add\"", "data-optional=\"false\"", "/js/password-")
                .containsPattern("id=\"password\"[^>]*required")
                .doesNotContain("id=\"closed\"", "id=\"locked\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theEditUserPageKeepsAnEmptyPasswordAndHasTheAccountSwitches(String design) throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        String edit = page(get("/users/edit/" + maria.getId()), design);

        assertThat(edit)
                .contains("action=\"/users/edit/" + maria.getId() + "\"", "value=\"maria\"", "data-optional=\"true\"",
                        "id=\"closed\"", "id=\"locked\"", "/js/password-")
                .doesNotContainPattern("id=\"password\"[^>]*required");
    }
}
