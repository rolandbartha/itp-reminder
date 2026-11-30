package net.rolibrt.itp_reminder.controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The REST API of the phone app: API key check, due entries, marking entries as reminded. The errors are
 * tested through the real server: MockMvc does not forward errors to /error the way the servlet container does.
 */
class ApiIT extends IntegrationTest {

    private static final String HEADER = "X-API-KEY";
    private static final String KEY = "your-secret-api-key";

    @Autowired
    private DataEntryRepository entries;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    private DataEntry reload(DataEntry entry) {
        return entries.findById(entry.getId()).orElseThrow();
    }

    /** A POST of this body to /api/update with the key, through the real server. */
    private HttpResponse<String> update(String contentType, String body) throws IOException, InterruptedException {
        HttpRequest.Builder request = request("/api/update").header(HEADER, KEY).POST(HttpRequest.BodyPublishers.ofString(body));
        if (contentType != null) {
            request.header("Content-Type", contentType);
        }
        return send(request);
    }

    /** The answer is the small JSON error of the API, never the HTML error page of the web pages. */
    private void assertJsonError(HttpResponse<String> response, int status, String error) throws IOException {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type ->
                assertThat(MediaType.parseMediaType(type).isCompatibleWith(MediaType.APPLICATION_JSON)).as(type).isTrue());
        JsonNode body = json.readTree(response.body());
        assertThat(body.size()).as(response.body()).isEqualTo(2);
        assertThat(body.path("error").asText()).isEqualTo(error);
        assertThat(body.path("status").asInt()).isEqualTo(status);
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
    void listsTheExpiredVehiclesAndTheVehiclesUpToTheLastDayOfTheWindow() throws Exception {
        // reminder_days = 10, so the window ends 11 days from today ("today" from Java, as on Home)
        data.entryExpiringIn("EXPIRED", -3, false);
        data.entryExpiringIn("TODAY", 0, false);
        data.entryExpiringIn("LAST-DAY", 11, false);
        data.entryExpiringIn("DAY-AFTER", 12, false);

        mvc.perform(get("/api/entries").header(HEADER, KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tag", containsInAnyOrder("EXPIRED", "TODAY", "LAST-DAY")))
                .andExpect(jsonPath("$[?(@.tag == 'EXPIRED')].expired").value(true))
                .andExpect(jsonPath("$[?(@.tag == 'EXPIRED')].soon").value(false))
                .andExpect(jsonPath("$[?(@.tag == 'TODAY')].soon").value(true))
                .andExpect(jsonPath("$[?(@.tag == 'LAST-DAY')].expired").value(false))
                .andExpect(jsonPath("$[?(@.tag == 'LAST-DAY')].soon").value(true));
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
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").value(ApiController.NO_IDS))
                .andExpect(jsonPath("$.status").value(400));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"ids\":null}", "{\"ids\":[]}", "{\"id\":[1]}"})
    void anUpdateWithoutIdsIsABadRequestInJson(String body) throws Exception {
        assertJsonError(update("application/json", body), 400, ApiController.NO_IDS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"ids\":[1", "not json", "", "null", "{\"ids\":[\"BH 12 KLM\"]}", "[1, 2]"})
    void aBodyThatIsNotTheJsonOfAnUpdateIsABadRequestInJson(String body) throws Exception {
        DataEntry entry = data.entryExpiringIn("DUE", 4, false);

        assertJsonError(update("application/json", body), 400, "Bad Request");
        assertThat(reload(entry).isReminded()).isFalse();
    }

    @Test
    void aBodyThatIsNotJsonIsUnsupportedMediaTypeInJson() throws Exception {
        String body = "{\"ids\":[1]}";

        assertJsonError(update("text/plain", body), 415, "Unsupported Media Type");
        assertJsonError(update(null, body), 415, "Unsupported Media Type");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/no-such-path", "/api/entries/1", "/api"})
    void anUnknownApiPathIsNotFoundInJson(String path) throws Exception {
        assertJsonError(send(request(path).header(HEADER, KEY)), 404, "Not Found");
    }

    @Test
    void anEncodedApiPathGetsTheJsonErrorsToo() throws Exception {
        // "%61" is "a": the handler mappings, TrafficFilter and the error page read the decoded path
        HttpResponse<String> notFound = send(request("/%61pi/no-such-path").header(HEADER, KEY));
        HttpResponse<String> wrongMethod = send(request("/%61pi/update").header(HEADER, KEY));

        assertJsonError(notFound, 404, "Not Found");
        assertJsonError(wrongMethod, 405, "Method Not Allowed");
        assertThat(wrongMethod.headers().firstValue("Allow")).hasValue("POST");
    }

    @Test
    void aWrongMethodIsMethodNotAllowedInJson() throws Exception {
        HttpResponse<String> getUpdate = send(request("/api/update").header(HEADER, KEY));
        HttpResponse<String> postEntries = send(request("/api/entries").header(HEADER, KEY)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")));

        assertJsonError(getUpdate, 405, "Method Not Allowed");
        assertThat(getUpdate.headers().firstValue("Allow")).hasValue("POST");
        assertJsonError(postEntries, 405, "Method Not Allowed");
        assertThat(postEntries.headers().firstValue("Allow")).hasValue("GET");
    }

    @Test
    void aServerErrorIsInJsonWithoutTheDetailsOfTheFailure() throws Exception {
        DataEntry entry = data.entryExpiringIn("DUE", 4, false);
        // The database itself refuses the update
        jdbc.execute("CREATE TRIGGER fail_api_update BEFORE UPDATE ON data_entry FOR EACH ROW "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'");
        HttpResponse<String> response;
        try {
            response = update("application/json", "{\"ids\":[" + entry.getId() + "]}");
        } finally {
            jdbc.execute("DROP TRIGGER fail_api_update");
        }

        assertJsonError(response, 500, "Internal Server Error");
        assertThat(response.body()).doesNotContain("test failure");
        assertThat(reload(entry).isReminded()).isFalse();
    }

    @Test
    void theKeyCheckStillAnswersWithPlainTextAndNoJson() throws Exception {
        // As before the JSON errors: 401, the text "Invalid API Key" and no content type, also for an
        // unknown path or a bad body
        for (HttpRequest.Builder request : new HttpRequest.Builder[]{request("/api/entries"),
                request("/api/entries").header(HEADER, "wrong-key"), request("/api/no-such-path"),
                request("/api/update").POST(HttpRequest.BodyPublishers.ofString("not json"))}) {
            HttpResponse<String> response = send(request);

            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).isEqualTo("Invalid API Key");
            assertThat(response.headers().firstValue("Content-Type")).isEmpty();
        }
    }
}
