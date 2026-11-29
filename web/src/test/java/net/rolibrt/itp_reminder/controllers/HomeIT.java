package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The home page: vehicles inside the reminder window that were not reminded yet. */
class HomeIT extends IntegrationTest {

    @Autowired
    private DataEntryRepository entries;

    @Test
    void showsOnlyDueVehiclesThatWereNotRemindedYet() throws Exception {
        data.entryExpiringIn("DUE-1", 4, false);
        data.entryExpiringIn("DUE-2", 9, false);
        data.entryExpiringIn("LATER", 60, false);
        data.entryExpiringIn("REMINDED", 4, true);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("DUE-1", "DUE-2").doesNotContain("LATER", "REMINDED");
    }

    @Test
    void theNewDesignShowsTheCountsAndTheMostUrgentVehicleFirst() throws Exception {
        data.entryExpiringIn("SOON", 5, false);
        data.entryExpiringIn("EXPIRED", -3, false);
        data.entryExpiringIn("REMINDED", 4, true);
        data.entryExpiringIn("LATER", 60, false);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                        .header("Accept-Language", "en"))
                .andExpect(model().attribute("counts", allOf(
                        hasProperty("total", is(4L)),
                        hasProperty("expired", is(1L)),
                        hasProperty("expiringThisWeek", is(2L)))))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("kpi-grid", "Needs a reminder", "Expired 3 days ago", "5 days")
                .doesNotContain("REMINDED", "LATER");
        assertThat(page.indexOf("EXPIRED")).isLessThan(page.indexOf("SOON"));
    }

    @Test
    void theSubtitleNamesTheLastExpiryDayThatHomeLists() throws Exception {
        // reminder_days = 10, so Home lists the vehicles that expire up to 11 days from today
        LocalDate lastDay = LocalDate.now().plusDays(11);
        data.entryExpiringIn("LAST-DAY", 11, false);
        data.entryExpiringIn("DAY-AFTER", 12, false);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                        .header("Accept-Language", "en"))
                .andExpect(model().attribute("reminderEnd", lastDay))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("reminder window: until " + lastDay.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)))
                .contains("LAST-DAY").doesNotContain("DAY-AFTER");
    }

    @Test
    void homeListsTheSameVehiclesAsThePhoneApi() throws Exception {
        data.entryExpiringIn("EXPIRED", -3, false);
        data.entryExpiringIn("TODAY", 0, false);
        data.entryExpiringIn("LAST-DAY", 11, false);
        data.entryExpiringIn("DAY-AFTER", 12, false);
        data.entryExpiringIn("REMINDED", 4, true);

        @SuppressWarnings("unchecked")
        List<DataEntryListDto> home = (List<DataEntryListDto>) mvc.perform(get("/home")
                        .with(loggedInAs(data.user("maria", Role.MODERATOR))))
                .andReturn().getModelAndView().getModel().get("entries");
        String api = mvc.perform(get("/api/entries").header("X-API-KEY", "your-secret-api-key"))
                .andReturn().getResponse().getContentAsString();

        assertThat(home).extracting(DataEntryListDto::getTag).containsExactlyInAnyOrder("EXPIRED", "TODAY", "LAST-DAY");
        assertThat(home).allSatisfy(entry -> assertThat(api).contains("\"tag\":\"" + entry.getTag() + "\""));
        assertThat(api).doesNotContain("DAY-AFTER", "REMINDED");
    }

    @Test
    void aVehicleAtTheEdgeOfTheWindowIsAmberOnHomeAndInTheList() throws Exception {
        // reminder_days = 10, so the window is 11 days: Home lists it, and both pages show it amber
        data.entryExpiringIn("EDGE", 11, false);
        WebUser moderator = data.user("maria", Role.MODERATOR);

        String home = mvc.perform(get("/home").with(loggedInAs(moderator))).andReturn().getResponse().getContentAsString();
        String list = mvc.perform(get("/entries").with(loggedInAs(moderator))).andReturn().getResponse().getContentAsString();

        assertThat(home).contains("EDGE", "days-pill tone-warn");
        assertThat(list).contains("EDGE", "days-pill tone-warn");
    }

    @Test
    void theDaysLeftAreInTheChosenLanguage() throws Exception {
        data.entryExpiringIn("SOON", 5, false);
        data.entryExpiringIn("EXPIRED", -3, false);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                        .cookie(new Cookie("lang", "ro")))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("De reamintit", "Expirat de 3 zile", "5 zile");
    }

    @Test
    void theClassicHomeIsTheOldListWithoutCards() throws Exception {
        data.entryExpiringIn("SOON", 5, false);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                        .cookie(new Cookie("design", "classic")))
                .andExpect(model().attributeDoesNotExist("counts"))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Expiring Entries", "SOON").doesNotContain("kpi-grid", "days-pill");
    }

    @Test
    void vehiclesWithDetailsShowANoteButton() throws Exception {
        DataEntry withDetails = data.entryExpiringIn("DUE-1", 4, false);
        withDetails.setDetails("Dacia Logan");
        entries.save(withDetails);
        data.entryExpiringIn("DUE-2", 4, false);

        String page = mvc.perform(get("/home").with(loggedInAs(data.user("maria", Role.MODERATOR))))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).containsOnlyOnce("bi-sticky-fill").contains("data-bs-content=\"Dacia Logan\"");
    }
}
