package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** The saved marks that wait for the server, the name of their server, and old saved marks. */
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

    // --- marks saved by earlier builds of release 1.2

    private static final String SERVER = PendingMarks.server("https://itp.example.ro/api");

    @Test
    public void theOldListForEveryServerGoesToTheServerInSettingsOnce() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("ids", "2,3").commit();
        PendingMarks marks = new PendingMarks(prefs);

        marks.migrate(SERVER);

        assertEquals(Arrays.asList(2L, 3L), new ArrayList<>(marks.ids(SERVER)));
        assertFalse("the old key is gone", prefs.contains("ids"));
        marks.migrate(SERVER); // a second start changes nothing
        assertEquals(Arrays.asList(2L, 3L), new ArrayList<>(marks.ids(SERVER)));
    }

    @Test
    public void aFullAddressOfAnEarlierBuildGoesToTheNameOfItsServer() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("ids@https://itp.example.ro/api/update", "5")
                .putString("ids@http://other.example.ro:8080/api/update", "7").commit();
        PendingMarks marks = new PendingMarks(prefs);

        marks.migrate(SERVER);

        assertEquals(Collections.singleton(5L), marks.ids(SERVER));
        assertEquals(Collections.singleton(7L), marks.ids(PendingMarks.server("http://other.example.ro:8080/api")));
        assertFalse(prefs.contains("ids@https://itp.example.ro/api/update"));
        assertFalse(prefs.contains("ids@http://other.example.ro:8080/api/update"));
    }

    @Test
    public void oldIdsJoinTheIdsThatAlreadyWaitWithoutCountingTwice() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        PendingMarks marks = new PendingMarks(prefs);
        marks.add(SERVER, 3);
        prefs.edit().putString("ids", "2,3").commit();

        marks.migrate(SERVER);

        assertEquals(Arrays.asList(3L, 2L), new ArrayList<>(marks.ids(SERVER)));
    }

    @Test
    public void namesOfTodayAndOtherKeysStayAsTheyAre() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        PendingMarks marks = new PendingMarks(prefs);
        marks.add(SERVER, 4);
        marks.sendProgress(1, 3);

        marks.migrate(PendingMarks.server("https://another.example.ro/api"));

        assertEquals(Collections.singleton(4L), marks.ids(SERVER));
        assertArrayEquals(new int[]{1, 3}, marks.takeStoppedSend());
    }
}
