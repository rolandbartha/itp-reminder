package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** The saved text of the vehicles that wait for their mark, and the name of their server. */
public class PendingMarksTest {

    @Test
    public void theIdsKeepTheirOrder() {
        assertEquals(Arrays.asList(3L, 1L, 2L), new ArrayList<>(PendingMarks.parse("3,1,2")));
        assertEquals("3,1,2", PendingMarks.format(Arrays.asList(3L, 1L, 2L)));
    }

    @Test
    public void formatAndParseGiveTheSameIds() {
        assertEquals(Arrays.asList(2L, 30L, 400L),
                new ArrayList<>(PendingMarks.parse(PendingMarks.format(Arrays.asList(2L, 30L, 400L)))));
    }

    @Test
    public void noTextMeansNoIds() {
        assertTrue(PendingMarks.parse("").isEmpty());
        assertTrue(PendingMarks.parse(null).isEmpty());
        assertEquals("", PendingMarks.format(Collections.emptyList()));
    }

    @Test
    public void aDamagedPartIsLeftOutAndAnIdCountsOnce() {
        assertEquals(Arrays.asList(2L, 5L), new ArrayList<>(PendingMarks.parse(" 2, x,,5,2")));
    }

    @Test
    public void theServerIsHostPortAndPathOfThePostUpdateAddress() {
        assertEquals("itp.example.ro/api/update", PendingMarks.server("https://itp.example.ro/api"));
        assertEquals("itp.example.ro:8080/api/update", PendingMarks.server("http://itp.example.ro:8080/api"));
    }

    @Test
    public void writingsOfTheSameAddressAreTheSameServer() {
        String server = PendingMarks.server("http://itp.example.ro/api");
        assertEquals(server, PendingMarks.server("HTTP://ITP.example.ro:80/api"));
        assertEquals(server, PendingMarks.server(" http://itp.example.ro/api "));
    }

    @Test
    public void slashesAtTheEndDoNotCount() {
        String server = PendingMarks.server("https://itp.example.ro/api");
        assertEquals(server, PendingMarks.server("https://itp.example.ro/api/"));
        assertEquals(server, PendingMarks.server("https://itp.example.ro/api//"));
    }

    @Test
    public void theSchemeDoesNotCount() {
        assertEquals(PendingMarks.server("http://itp.example.ro/api"), PendingMarks.server("https://itp.example.ro/api"));
        assertEquals(PendingMarks.server("http://itp.example.ro:8080/api"),
                PendingMarks.server("https://itp.example.ro:8080/api"));
    }

    @Test
    public void anotherHostPortOrPathIsAnotherServer() {
        String server = PendingMarks.server("https://a.example.ro/api");
        assertNotEquals(server, PendingMarks.server("https://b.example.ro/api"));
        assertNotEquals(server, PendingMarks.server("https://a.example.ro:8443/api"));
        assertNotEquals(server, PendingMarks.server("https://a.example.ro/api2"));
        assertNotEquals("the path keeps its case", server, PendingMarks.server("https://a.example.ro/API"));
    }

    @Test
    public void anAddressOkHttpCannotReadStaysAsItIs() {
        assertEquals("not a url/update", PendingMarks.server("not a url"));
    }
}
