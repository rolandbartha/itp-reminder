package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;

/** The state of a send that outlives a recreate of the main screen. */
public class SendSessionTest {

    private static DataEntry vehicle(long id) {
        LocalDate expiry = LocalDate.of(2026, 12, 1);
        return new DataEntry(id, "+40723555019", "BH 0" + id + " ABC", expiry.minusYears(1), expiry,
                "maria", false, false, true, null);
    }

    @Test
    public void overlappingUpdatesCountUntilTheLastAnswer() {
        SendSession session = new SendSession();
        assertFalse(session.updateRunning());

        session.updateStarted(); // the update of a send
        session.updateStarted(); // a retry of older marks at the same time
        session.updateEnded();
        assertTrue("one update still waits for its answer", session.updateRunning());
        session.updateEnded();
        assertFalse(session.updateRunning());

        session.updateEnded(); // an extra answer never makes the count negative
        session.updateStarted();
        assertTrue(session.updateRunning());
    }

    @Test
    public void aSendKnowsItsServerTotalAndTheVehiclesStillToHandle() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, "https://a.example.ro/api/update");

        assertTrue(session.sending);
        assertTrue(session.realRun);
        assertEquals("https://a.example.ro/api/update", session.server);
        assertEquals(2, session.total);
        assertEquals(new HashSet<>(Arrays.asList(2L, 3L)), session.queuedIds());

        session.queue.poll();
        assertEquals(new HashSet<>(Arrays.asList(3L)), session.queuedIds());

        session.end();
        assertFalse(session.sending);
        assertTrue(session.queuedIds().isEmpty());
    }
}
