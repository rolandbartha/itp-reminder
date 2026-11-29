package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The address, header name, key and server name of a POST /update. */
public class UpdateTargetTest {

    @Test
    public void theTargetKeepsWhatSettingsHadWhenItWasMade() {
        UpdateTarget target = new UpdateTarget("https://itp.example.ro/api", "X-API-KEY", "secret-key");

        assertEquals("https://itp.example.ro/api/update", target.url);
        assertEquals("X-API-KEY", target.header);
        assertEquals("secret-key", target.key);
        assertEquals(PendingMarks.server("https://itp.example.ro/api"), target.server);
    }
}
