package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/** When a real send goes on with the next vehicle, for each order of screen events. */
public class RealSendStepsTest {

    private final RealSendSteps steps = new RealSendSteps();

    @Before
    public void aSendStarts() {
        steps.reset();
    }

    /** The SMS app opens for a vehicle and the user comes back: the step is scheduled. */
    private void openTheSmsAppAndComeBack() {
        steps.smsAppOpened();
        assertFalse("nothing to cancel", steps.paused());
        assertTrue("schedule the step after the return", steps.resumed());
    }

    @Test
    public void theReturnFromTheSmsAppSchedulesTheNextVehicle() {
        openTheSmsAppAndComeBack();

        assertTrue("go on with the next vehicle", steps.stepDue(true));
    }

    @Test
    public void aResumeWithoutTheSmsAppSchedulesNothing() {
        // For example the return from the SMS permission dialog: no second send loop
        assertFalse(steps.paused());
        assertFalse(steps.resumed());

        steps.smsAppOpened(); // the SMS app was started, but the screen was not paused yet
        assertFalse(steps.resumed());
    }

    @Test
    public void leavingTheScreenDuringTheDelayCancelsTheStepAndTheNextResumeGoesOn() {
        openTheSmsAppAndComeBack();

        assertTrue("Home or Back during the delay: cancel the step", steps.paused());
        assertTrue("back on the screen: schedule the step again", steps.resumed());
        assertTrue(steps.stepDue(true));
    }

    @Test
    public void leavingTheScreenSeveralTimesKeepsOneStep() {
        openTheSmsAppAndComeBack();

        assertTrue(steps.paused());
        assertFalse("already cancelled", steps.paused());
        assertTrue(steps.resumed());
        assertFalse("already scheduled: no second step", steps.resumed());
        assertTrue(steps.stepDue(true));
        assertFalse("the step ran once", steps.stepDue(true));
    }

    @Test
    public void aStepThatFindsTheScreenHiddenWaitsForTheNextResume() {
        openTheSmsAppAndComeBack();

        assertFalse("never open the SMS app from a hidden screen", steps.stepDue(false));
        assertTrue("the next resume goes on", steps.resumed());
        assertTrue(steps.stepDue(true));
    }

    @Test
    public void aCancelledStepDoesNotRun() {
        openTheSmsAppAndComeBack();
        assertTrue(steps.paused());

        assertFalse(steps.stepDue(true));
    }

    @Test
    public void theEndOfTheSendForgetsTheWaitingStep() {
        openTheSmsAppAndComeBack();
        assertTrue(steps.paused());

        steps.reset();

        assertFalse("nothing to continue after the end", steps.resumed());
        assertFalse(steps.stepDue(true));
    }

    @Test
    public void eachVehicleNeedsItsOwnReturn() {
        openTheSmsAppAndComeBack();
        assertTrue(steps.stepDue(true));

        steps.smsAppOpened(); // the next vehicle
        assertFalse("not back from the second SMS app yet", steps.resumed());
        assertFalse(steps.paused());
        assertTrue(steps.resumed());
        assertTrue(steps.stepDue(true));
    }
}
