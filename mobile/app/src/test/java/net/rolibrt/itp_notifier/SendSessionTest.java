package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;

/** The state of a send that outlives a recreate of the main screen. */
public class SendSessionTest {

    private static final UpdateTarget SERVER_A = new UpdateTarget("https://a.example.ro/api", "X-API-KEY", "secret-key");

    private static DataEntry vehicle(long id) {
        LocalDate expiry = LocalDate.of(2026, 12, 1);
        return new DataEntry(id, "+40723555019", "BH 0" + id + " ABC", expiry.minusYears(1), expiry,
                "maria", false, false, true, null);
    }

    @Test
    public void theListLoadsBelongToTheSessionSoARebuiltScreenOutranksTheOldOne() {
        SendSession session = new SendSession();
        int oldScreen = session.loads.start(); // Save in Settings loads the list, then the screen is rebuilt
        int newScreen = session.loads.start(); // the rebuilt screen loads its own list

        assertFalse("the old screen's answer does not count", session.loads.isNewest(oldScreen));
        assertTrue(session.loads.isNewest(newScreen));
        // An update of the old screen ends after the new screen's load started: it stays hidden there
        session.loads.marked(SERVER_A.server, Arrays.asList(5L));
        assertEquals(new HashSet<>(Arrays.asList(5L)), session.loads.hiddenFor(newScreen, SERVER_A.server));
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
    public void theSendUsesCopiesThatALaterChangeOfTheListDoesNotReach() {
        DataEntry onScreen = vehicle(3);
        SendSession session = new SendSession();
        session.start(Arrays.asList(onScreen), true, SERVER_A);

        onScreen.setPhone("+40700000333"); // for example another customer with id 3 after a reload
        onScreen.setTag("CJ 33 OTH");
        onScreen.setSelected(false);

        DataEntry next = session.next();
        assertEquals("+40723555019", next.getPhone());
        assertEquals("BH 03 ABC", next.getTag());
        assertNull("the end of the send", session.next());
    }

    @Test
    public void aVehicleTheUserTookOutIsSkippedAndCanBePutBack() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4)), true, SERVER_A);

        session.userSelected(3, false);
        session.userSelected(4, false);
        session.userSelected(4, true); // checked again
        session.userSelected(9, false); // not in the send: nothing changes

        assertTrue(session.willSend(2));
        assertFalse("taken out", session.willSend(3));
        assertTrue("put back", session.willSend(4));
        assertFalse("not in the send", session.willSend(9));
        assertEquals(Long.valueOf(2), session.next().getId());
        assertEquals("3 is skipped", Long.valueOf(4), session.next().getId());
        assertNull(session.next());
    }

    @Test
    public void theVehiclesTheListDoesNotShowAreTakenOut() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4)), true, SERVER_A);

        session.takeOutAllBut(new HashSet<>(Arrays.asList(2L, 7L))); // a filter hides 3 and 4

        assertTrue(session.willSend(2));
        assertFalse(session.willSend(3));
        assertFalse(session.willSend(4));
        assertEquals(Long.valueOf(2), session.next().getId());
        assertNull(session.next());
    }

    @Test
    public void aVehicleWhosePhoneNumberIsGoneOrChangedIsTakenOut() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4), vehicle(5)), true, SERVER_A);

        DataEntry sameNumberOtherWriting = vehicle(2);
        sameNumberOtherWriting.setPhone("+40 723 555 019");
        DataEntry noNumber = vehicle(3);
        noNumber.setPhone("");
        DataEntry otherNumber = vehicle(4);
        otherNumber.setPhone("+40700000444");
        session.takeOutChangedPhones(Arrays.asList(sameNumberOtherWriting, noNumber, otherNumber)); // 5: not listed

        assertTrue("the same number in another writing", session.willSend(2));
        assertFalse("no number any more", session.willSend(3));
        assertFalse("another number", session.willSend(4));
        assertTrue("not in this list: only takeOutAllBut decides", session.willSend(5));
        assertEquals("the copy keeps its number", "+40723555019", session.next().getPhone());
    }

    @Test
    public void theNationalFormOfTheSameNumberIsNoChange() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2)), true, SERVER_A); // +40723555019

        DataEntry national = vehicle(2);
        national.setPhone("0723 555 019");
        session.takeOutChangedPhones(Arrays.asList(national));

        assertTrue(session.willSend(2));
        assertEquals(0, session.skippedCount());
    }

    @Test
    public void aVehicleCheckedAgainAfterItsNumberChangedGetsTheNewNumber() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4)), true, SERVER_A);
        DataEntry changed = vehicle(3);
        changed.setPhone("+40 700 000 333");
        session.takeOutChangedPhones(Arrays.asList(vehicle(2), changed, vehicle(4)));
        assertFalse("taken out by the reload", session.willSend(3));

        session.userSelected(3, true); // the list shows the new number, and the user checks it again

        assertTrue(session.willSend(3));
        assertEquals(0, session.skippedCount());
        assertEquals("+40723555019", session.next().getPhone());
        DataEntry third = session.next();
        assertEquals(Long.valueOf(3), third.getId());
        assertEquals("the number the list shows, in its place in the order", "+40 700 000 333", third.getPhone());
        assertEquals(Long.valueOf(4), session.next().getId());
    }

    @Test
    public void aNumberThatChangesBackIsSentToTheNumberTheListShows() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2)), true, SERVER_A); // +40723555019
        DataEntry typo = vehicle(2);
        typo.setPhone("+40 700 000 333");
        session.takeOutChangedPhones(Arrays.asList(typo));
        DataEntry fixed = vehicle(2);
        fixed.setPhone("0723 555 019"); // the typo fixed on the web, in another form
        session.takeOutChangedPhones(Arrays.asList(fixed));
        assertFalse("still out until the user checks it again", session.willSend(2));
        assertEquals(1, session.skippedCount());

        session.userSelected(2, true);

        assertTrue(session.willSend(2));
        assertEquals("never the number in between", "+40723555019", session.next().getPhone());
    }

    @Test
    public void aVehicleCheckedAgainAfterTheSendWentPastItStillGetsItsSms() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4)), true, SERVER_A);
        session.userSelected(3, false);
        assertEquals(Long.valueOf(2), session.next().getId());
        assertEquals("3 is passed", Long.valueOf(4), session.next().getId());

        session.userSelected(3, true); // the list shows it checked again
        session.userSelected(2, true); // handed out already: never a second SMS

        assertTrue(session.willSend(3));
        assertFalse(session.willSend(2));
        assertEquals(Long.valueOf(3), session.next().getId());
        assertNull(session.next());
    }

    @Test
    public void aVehicleWithANewNumberCheckedAgainAfterTheSendWentPastItGetsTheNewNumber() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4)), true, SERVER_A);
        assertEquals(Long.valueOf(2), session.next().getId());
        DataEntry changed = vehicle(3);
        changed.setPhone("+40 700 000 333");
        session.takeOutChangedPhones(Arrays.asList(changed, vehicle(4))); // 2 got its SMS: no longer listed
        assertEquals("3 is passed", Long.valueOf(4), session.next().getId());

        session.userSelected(3, true);

        DataEntry third = session.next();
        assertEquals(Long.valueOf(3), third.getId());
        assertEquals("the number the list shows", "+40 700 000 333", third.getPhone());
        assertNull(session.next());
    }

    @Test
    public void theSendEndsWhenOnlyVehiclesTakenOutAreLeft() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A);
        session.userSelected(3, false);

        assertEquals(Long.valueOf(2), session.next().getId());
        assertNull("only 3 is left, and it is taken out", session.next());
        assertNull(session.next());
        assertEquals("3 waits for a check until the end", new HashSet<>(Arrays.asList(3L)), session.queuedIds());
        assertFalse(session.willSend(3));

        session.end();
        assertTrue(session.queuedIds().isEmpty());
    }

    @Test
    public void aVehicleThatLeavesTheListAndComesBackWithTheSameNumberCanBeCheckedAgain() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A);
        session.takeOutAllBut(new HashSet<>(Arrays.asList(3L))); // 2 is no longer in the list
        assertEquals("2 is passed", Long.valueOf(3), session.next().getId());

        // 2 is in the list again, with the same number: it stays out until the user checks it
        session.takeOutAllBut(new HashSet<>(Arrays.asList(2L, 3L)));
        session.takeOutChangedPhones(Arrays.asList(vehicle(2), vehicle(3)));
        assertFalse(session.willSend(2));
        assertEquals(1, session.skippedCount());

        session.userSelected(2, true);

        assertTrue(session.willSend(2));
        assertEquals(0, session.skippedCount());
        assertEquals("+40723555019", session.next().getPhone());
        assertNull(session.next());
    }

    @Test
    public void aVehicleThatLeavesTheListAndComesBackWithAnotherNumberGetsTheNewNumber() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A);
        session.takeOutAllBut(new HashSet<>(Arrays.asList(3L))); // 2 is no longer in the list
        assertEquals("2 is passed", Long.valueOf(3), session.next().getId());

        DataEntry otherNumber = vehicle(2);
        otherNumber.setPhone("+40 700 000 222");
        session.takeOutAllBut(new HashSet<>(Arrays.asList(2L, 3L)));
        session.takeOutChangedPhones(Arrays.asList(otherNumber, vehicle(3)));
        assertFalse(session.willSend(2));
        assertEquals(1, session.skippedCount());

        session.userSelected(2, true);

        DataEntry second = session.next();
        assertEquals(Long.valueOf(2), second.getId());
        assertEquals("the number the list shows", "+40 700 000 222", second.getPhone());
        assertNull(session.next());
    }

    @Test
    public void aNumberThatChangesBackAfterARecheckTakesTheVehicleOutAgain() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A); // 2: +40723555019 (A)
        DataEntry numberB = vehicle(2);
        numberB.setPhone("+40 700 000 222");
        session.takeOutChangedPhones(Arrays.asList(numberB, vehicle(3)));
        session.userSelected(2, true); // the copy gets number B
        assertTrue(session.willSend(2));

        session.takeOutChangedPhones(Arrays.asList(vehicle(2), vehicle(3))); // the list shows A again
        assertFalse("the copy has B: out again", session.willSend(2));
        assertEquals(1, session.skippedCount());
        assertEquals("2 is passed", Long.valueOf(3), session.next().getId());

        session.userSelected(2, true);

        assertEquals("the number the list shows", "+40723555019", session.next().getPhone());
        assertNull(session.next());
    }

    @Test
    public void aNumberThatWasGoneAndComesBackChangedGetsTheNewNumber() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A);
        DataEntry noNumber = vehicle(2);
        noNumber.setPhone("");
        session.takeOutChangedPhones(Arrays.asList(noNumber, vehicle(3)));
        DataEntry numberB = vehicle(2);
        numberB.setPhone("+40 700 000 222");
        session.takeOutChangedPhones(Arrays.asList(numberB, vehicle(3)));
        assertFalse(session.willSend(2));
        assertEquals("2 is passed", Long.valueOf(3), session.next().getId());

        session.userSelected(2, true);

        assertTrue(session.willSend(2));
        assertEquals("+40 700 000 222", session.next().getPhone());
        assertNull(session.next());
    }

    @Test
    public void aClosedResultIsForgottenButNotANewerOne() {
        SendSession session = new SendSession();
        String text = "Test mode: no SMS was sent.";
        session.result = text;
        session.resultUntil = 1_000;
        session.result = text; // a newer send with the same result
        session.resultUntil = 9_000;

        session.resultClosed(text, 1_000); // the older bar's exit animation ends late
        assertEquals("the newer result stays", text, session.result);
        session.resultClosed("Another result.", 9_000);
        assertEquals(text, session.result);

        session.resultClosed(text, 9_000); // its own bar: OK, a swipe or the time is over
        assertNull(session.result);
    }

    @Test
    public void aNumberThatComesBackAfterItWasGoneCanBeCheckedAgain() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2)), true, SERVER_A);
        DataEntry noNumber = vehicle(2);
        noNumber.setPhone("");
        session.takeOutChangedPhones(Arrays.asList(noNumber));
        session.takeOutChangedPhones(Arrays.asList(vehicle(2))); // the number is back

        session.userSelected(2, true);

        assertTrue(session.willSend(2));
        assertEquals(0, session.skippedCount());
        assertEquals("+40723555019", session.next().getPhone());
    }

    @Test
    public void aNumberThatChangesTwiceUsesTheLastOne() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2)), true, SERVER_A);
        DataEntry first = vehicle(2);
        first.setPhone("+40 700 000 111");
        session.takeOutChangedPhones(Arrays.asList(first));
        DataEntry second = vehicle(2);
        second.setPhone("+40 700 000 222");
        session.takeOutChangedPhones(Arrays.asList(second));

        session.userSelected(2, true);

        assertEquals("+40 700 000 222", session.next().getPhone());
    }

    @Test
    public void aVehicleWhoseNumberIsGoneStaysOutWhenCheckedAgain() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2)), true, SERVER_A);
        DataEntry noNumber = vehicle(2);
        noNumber.setPhone("");
        session.takeOutChangedPhones(Arrays.asList(noNumber));

        session.userSelected(2, true);

        assertFalse("no number to send to", session.willSend(2));
        assertNull(session.next());
    }

    @Test
    public void onlyTheVehiclesAReloadTookOutCountAsSkipped() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3), vehicle(4), vehicle(5)), true, SERVER_A);

        session.userSelected(2, false); // the user: not skipped
        session.takeOutAllBut(new HashSet<>(Arrays.asList(2L, 4L, 5L))); // 3 is no longer listed
        DataEntry otherNumber = vehicle(4);
        otherNumber.setPhone("+40700000444");
        session.takeOutChangedPhones(Arrays.asList(otherNumber)); // 4 has another number
        assertEquals(2, session.skippedCount());

        session.userSelected(3, true); // the user puts 3 back
        assertEquals(1, session.skippedCount());
        session.end();
        assertEquals(0, session.skippedCount());
    }

    @Test
    public void aNewSendForgetsTheVehiclesTakenOutOfTheLastOne() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(3)), true, SERVER_A);
        session.userSelected(3, false);
        session.end();

        session.start(Arrays.asList(vehicle(3)), true, SERVER_A);
        assertTrue(session.willSend(3));
        assertEquals(Long.valueOf(3), session.next().getId());
    }

    @Test
    public void aSendKnowsItsServerTotalAndTheVehiclesStillToHandle() {
        SendSession session = new SendSession();
        session.start(Arrays.asList(vehicle(2), vehicle(3)), true, SERVER_A);

        assertTrue(session.sending);
        assertTrue(session.realRun);
        assertEquals(PendingMarks.server("https://a.example.ro/api"), session.server);
        assertEquals("https://a.example.ro/api/update", session.target.url);
        assertEquals("secret-key", session.target.key);
        assertEquals(2, session.total);
        assertEquals(new HashSet<>(Arrays.asList(2L, 3L)), session.queuedIds());

        session.queue.poll();
        assertEquals(new HashSet<>(Arrays.asList(3L)), session.queuedIds());

        session.end();
        assertFalse(session.sending);
        assertTrue(session.queuedIds().isEmpty());
    }
}
