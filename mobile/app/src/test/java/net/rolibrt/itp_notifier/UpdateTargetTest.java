package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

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

    @Test
    public void anotherAddressHeaderOrKeyIsAnotherTarget() {
        UpdateTarget target = new UpdateTarget("https://itp.example.ro/api", "X-API-KEY", "secret-key");

        assertEquals(target, new UpdateTarget("https://itp.example.ro/api", "X-API-KEY", "secret-key"));
        assertEquals(target.hashCode(), new UpdateTarget("https://itp.example.ro/api", "X-API-KEY", "secret-key").hashCode());
        assertNotEquals(target, new UpdateTarget("https://other.example.ro/api", "X-API-KEY", "secret-key"));
        assertNotEquals(target, new UpdateTarget("https://itp.example.ro/api", "X-OTHER", "secret-key"));
        assertNotEquals(target, new UpdateTarget("https://itp.example.ro/api", "X-API-KEY", "other-key"));
        assertNotEquals(target, null);
    }
}
