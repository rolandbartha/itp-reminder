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

    private String page(MockHttpServletRequestBuilder request, String design) throws Exception {
        String html = mvc.perform(request.with(loggedInAs(data.admin())).cookie(new Cookie("design", design)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // A fragment name that is also an element name would select that element too (a second <head>)
        assertThat(html).containsOnlyOnce("<head>").containsOnlyOnce("<title>").containsOnlyOnce("<main");
        return html;
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theAddVehiclePageHasAnExamplePlateAndARequiredDate(String design) throws Exception {
        String add = page(get("/entries/add"), design);

        assertThat(add)
                .contains("action=\"/entries/add\"", "placeholder=\"BH01ABC\"", "id=\"phone\"", "data-months=\"36\"",
                        "/js/vehicle-form-", "/js/phone-", "intlTelInput.min.js")
                .containsPattern("id=\"date\"[^>]*required")
                .doesNotContain("id=\"reminded\"", "onclick=");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theEditVehiclePageHasTheRemindedSwitch(String design) throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", LocalDate.of(2025, 12, 2), 12, true);

        String edit = page(get("/entries/edit/" + entry.getId()), design);

        assertThat(edit)
                .contains("action=\"/entries/edit/" + entry.getId() + "\"", "value=\"BH 12 KLM\"", "value=\"2025-12-02\"")
                .containsPattern("id=\"reminded\"[^>]*checked")
                .doesNotContain("placeholder=\"BH01ABC\"", "onclick=")
                .doesNotContainPattern("id=\"date\"[^>]*required");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theAddUserPageRequiresAPassword(String design) throws Exception {
        String add = page(get("/users/add"), design);

        assertThat(add)
                .contains("action=\"/users/add\"", "data-optional=\"false\"", "/js/password-")
                .containsPattern("id=\"password\"[^>]*required")
                .doesNotContain("id=\"closed\"", "id=\"locked\"", "oninput=");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theEditUserPageKeepsAnEmptyPasswordAndHasTheAccountSwitches(String design) throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        String edit = page(get("/users/edit/" + maria.getId()), design);

        assertThat(edit)
                .contains("action=\"/users/edit/" + maria.getId() + "\"", "value=\"maria\"", "data-optional=\"true\"",
                        "id=\"closed\"", "id=\"locked\"")
                .doesNotContainPattern("id=\"password\"[^>]*required")
                .doesNotContain("oninput=");
    }
}
