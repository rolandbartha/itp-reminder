package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
