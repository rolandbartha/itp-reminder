package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The API key guards every address that reaches the API, also an address written with percent-encoding
 * ("/%61pi/entries" is "/api/entries" for Spring Security and Spring MVC). Real HTTP requests: MockMvc
 * does not keep the encoded address as the servlet container does.
 */
class ApiKeyIT extends IntegrationTest {

    private static final String HEADER = "X-API-KEY";
    private static final String KEY = "your-secret-api-key";

    @Autowired
    private DataEntryRepository entries;

    @Test
    void anEncodedApiAddressStillNeedsTheKey() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        for (String path : new String[]{"/api/entries", "/%61pi/entries", "/%61%70%69/entries", "/api/%65ntries"}) {
            HttpResponse<String> response = send(request(path).GET());

            assertThat(response.statusCode()).as(path).isEqualTo(401);
            assertThat(response.body()).as(path).doesNotContain("BH 12 KLM");
        }
    }

    @Test
    void anEncodedUpdateAddressWithoutTheKeyMarksNothing() throws Exception {
        DataEntry due = data.entryExpiringIn("BH 12 KLM", 4, false);

        HttpResponse<String> response = send(request("/%61pi/update").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"ids\":[" + due.getId() + "]}")));

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(entries.findById(due.getId()).orElseThrow().isReminded()).isFalse();
    }

    @Test
    void theRightKeyStillWorksOnAnEncodedAddress() throws Exception {
        data.entryExpiringIn("BH 12 KLM", 4, false);

        HttpResponse<String> response = send(request("/%61pi/entries").header(HEADER, KEY).GET());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("BH 12 KLM");
    }
}
