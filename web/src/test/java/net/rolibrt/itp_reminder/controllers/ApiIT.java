package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The REST API of the phone app: API key check, due entries, marking entries as reminded. */
class ApiIT extends IntegrationTest {

    private static final String HEADER = "X-API-KEY";
    private static final String KEY = "your-secret-api-key";

    @Autowired
    private DataEntryRepository entries;

    @Autowired
    private SettingsRepository settings;

    private DataEntry reload(DataEntry entry) {
        return entries.findById(entry.getId()).orElseThrow();
    }

    @Test
    void requestsWithoutTheKeyAreRefused() throws Exception {
        mvc.perform(get("/api/entries"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Invalid API Key"));
    }

    @Test
    void requestsWithAWrongKeyAreRefused() throws Exception {
        mvc.perform(get("/api/entries").header(HEADER, "wrong-key")).andExpect(status().isUnauthorized());
    }

    @Test
    void listsOnlyDueEntriesThatWereNotRemindedYet() throws Exception {
        DataEntry due = data.entryExpiringIn("DUE", 4, false);
        due.setDetails("Dacia Logan");
        entries.save(due);
        data.entryExpiringIn("ALREADY-REMINDED", 4, true);
        data.entryExpiringIn("LATER", 60, false);

        mvc.perform(get("/api/entries").header(HEADER, KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tag").value("DUE"))
                .andExpect(jsonPath("$[0].details").value("Dacia Logan"))
                .andExpect(jsonPath("$[0].soon").value(true))
                // The days-left values are for the web pages; the phone API stays the same
                .andExpect(jsonPath("$[0].daysLeft").doesNotExist())
                .andExpect(jsonPath("$[0].remindedAt").doesNotExist())
                .andExpect(jsonPath("$[0].remindedOn").doesNotExist())
                .andExpect(jsonPath("$[0].tone").doesNotExist());
    }

    @Test
    void theHeaderNameComesFromTheSettings() throws Exception {
        settings.save(new Setting("api-header-name", "X-ITP-KEY"));

        mvc.perform(get("/api/entries").header(HEADER, KEY)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/entries").header("X-ITP-KEY", KEY)).andExpect(status().isOk());
    }

    @Test
    void markingEntriesAsRemindedKeepsTheFirstReminderTime() throws Exception {
        DataEntry entry = data.entryExpiringIn("DUE", 4, false);
        String body = "{\"ids\":[" + entry.getId() + "]}";

        mvc.perform(post("/api/update").header(HEADER, KEY).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        Instant firstReminder = reload(entry).getRemindedAt();
        mvc.perform(post("/api/update").header(HEADER, KEY).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        assertThat(reload(entry).isReminded()).isTrue();
        assertThat(firstReminder).isNotNull();
        assertThat(reload(entry).getRemindedAt()).isEqualTo(firstReminder);
    }

    @Test
    void anEmptyListOfIdsIsABadRequest() throws Exception {
        mvc.perform(post("/api/update").header(HEADER, KEY).contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isBadRequest());
    }
}
