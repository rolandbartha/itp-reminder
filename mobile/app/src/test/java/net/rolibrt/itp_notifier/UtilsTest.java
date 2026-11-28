package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UtilsTest {

    @Test
    public void theServerNameIsTheHostOfTheApiAddress() {
        assertEquals("itp.example.ro", Utils.serverName("https://itp.example.ro/api"));
        assertEquals("192.0.2.10", Utils.serverName("http://192.0.2.10:8000/api"));
        assertEquals("localhost", Utils.serverName(" http://localhost/api "));
    }

    @Test
    public void anAddressWithoutAHostIsShownAsItIs() {
        assertEquals("itp.example.ro/api", Utils.serverName("itp.example.ro/api"));
        assertEquals("http://bad host/api", Utils.serverName("http://bad host/api"));
    }
}
