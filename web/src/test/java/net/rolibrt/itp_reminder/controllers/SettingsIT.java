package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The settings page (admins only). */
class SettingsIT extends IntegrationTest {

    @Autowired
    private SettingsRepository settings;

    private String stored(String key) {
        return settings.findById(key).orElseThrow().getValue();
    }

    @Test
    void theSettingsPageListsTheDefaultSettings() throws Exception {
        mvc.perform(get("/admin/settings").with(loggedInAs(data.admin())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"reminder_days\"")))
                .andExpect(content().string(containsString("name=\"account_lock_minutes\"")));
    }

    @Test
    void anAdminChangesTheReminderWindow() throws Exception {
        data.entryExpiringIn("LATER", 60, false);

        mvc.perform(post("/admin/settings").with(loggedInAs(data.admin())).with(csrf()).param("reminder_days", "70"))
                .andExpect(redirectedUrl("/admin/settings?success"));

        assertThat(stored("reminder_days")).isEqualTo("70");
        mvc.perform(get("/home").with(loggedInAs(data.admin())))
                .andExpect(content().string(containsString("LATER")));
    }

    @Test
    void moderatorsCannotChangeSettings() throws Exception {
        mvc.perform(post("/admin/settings").with(loggedInAs(data.user("maria", Role.MODERATOR))).with(csrf())
                        .param("reminder_days", "70"))
                .andExpect(status().isForbidden());

        assertThat(stored("reminder_days")).isEqualTo("10");
    }
}
