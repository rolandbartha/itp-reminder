package net.rolibrt.itp_notifier;

/**
 * Decides when a real send goes on with the next vehicle. The main screen opens the SMS app for one
 * vehicle at a time. When the user comes back to the screen, the next vehicle follows after a short
 * delay (the "step"). This class has no Android code, so unit tests can check every order of events.
 *
 * <p>The next SMS app may only open while the screen is in front. An SMS app started from a paused
 * screen does not pause the screen again, so the next resume does not continue: the send stalls, the
 * Send button stays disabled, and the server never marks the vehicles that already got their SMS.
 * So a pause cancels a waiting step, and the next resume schedules it again.
 */
final class RealSendSteps {

    private boolean smsAppOpened;  // the SMS app was started for the current vehicle
    private boolean leftForSmsApp; // the screen was paused after that, so the next resume is the return
    private boolean stepScheduled; // the step to the next vehicle waits for its delay
    private boolean stepOnResume;  // the screen was left before that step ran: schedule it on the next resume

    /** Forgets everything: call it when a send starts and when it ends. */
    void reset() {
        smsAppOpened = false;
        leftForSmsApp = false;
        stepScheduled = false;
        stepOnResume = false;
    }

    /** The SMS app was started for a vehicle. */
    void smsAppOpened() {
        smsAppOpened = true;
    }

    /**
     * The screen was paused.
     *
     * @return true when the caller must cancel the scheduled step; the next resume schedules it again
     */
    boolean paused() {
        if (smsAppOpened) {
            leftForSmsApp = true;
        }
        if (!stepScheduled) {
            return false;
        }
        stepScheduled = false;
        stepOnResume = true;
        return true;
    }

    /**
     * The screen was resumed during a real send.
     *
     * @return true when the caller must schedule the step to the next vehicle
     */
    boolean resumed() {
        if (stepScheduled || !(leftForSmsApp || stepOnResume)) {
            return false; // for example the return from the permission dialog: no second send loop
        }
        smsAppOpened = false;
        leftForSmsApp = false;
        stepOnResume = false;
        stepScheduled = true;
        return true;
    }

    /**
     * The delay of the scheduled step is over.
     *
     * @param screenInFront whether the screen is resumed now
     * @return true when the caller may go on with the next vehicle now
     */
    boolean stepDue(boolean screenInFront) {
        if (!stepScheduled) {
            return false; // cancelled, or the send ended meanwhile
        }
        stepScheduled = false;
        if (!screenInFront) {
            stepOnResume = true;
            return false;
        }
        return true;
    }
}
