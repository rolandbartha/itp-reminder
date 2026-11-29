package net.rolibrt.itp_reminder;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Smoke tests for the integration test setup itself. */
class ApplicationIT extends IntegrationTest {

    @Autowired
    private WebUserRepository users;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private DataEntryRepository entries;

    @Test
    void startsWithTheDefaultAdminAndSettings() {
        assertThat(users.findByUsername(TestData.ADMIN))
                .hasValueSatisfying(admin -> assertThat(admin.getRoles()).contains(Role.ADMIN));
        assertThat(settings.findAll()).extracting(Setting::getKey).contains(
                "reminder_days", "api-header-name", "api-key", "trusted_device_time", "account_lock_minutes");
    }

    @Test
    void servesTheLoginPageToAnonymousUsers() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"username\"")));
    }

    @Test
    void sendsAnonymousUsersToTheLoginPage() throws Exception {
        mvc.perform(get("/home"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void runsTheMariaDbOnlyQueryForDueEntries() {
        data.entryExpiringIn("DUE-1", 5, false);
        data.entryExpiringIn("LATER-1", 60, false);

        assertThat(entries.findDue(11, LocalDate.now())).extracting("tag").containsExactly("DUE-1");
    }
}
