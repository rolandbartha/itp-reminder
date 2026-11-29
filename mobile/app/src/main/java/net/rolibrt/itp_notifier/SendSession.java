package net.rolibrt.itp_notifier;

import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

/**
 * The state of a send. It belongs to the main screen, but it outlives the screen when Android
 * recreates it (a turn of the phone, a change of theme or language, also while the SMS app is open).
 * The new screen goes on with the same send, and POST /update runs once for all its vehicles.
 */
public class SendSession extends ViewModel {

    boolean sending;
    /** The mode when the send started; a change in Settings applies to the next send. */
    boolean realRun;
    /** The vehicles that the send did not handle yet. */
    final Queue<DataEntry> queue = new LinkedList<>();
    /** The vehicles handed to an SMS app: the server marks them as reminded after the last vehicle. */
    final List<Long> handedIds = new ArrayList<>();
    /** When a real send goes on with the next vehicle. */
    final RealSendSteps steps = new RealSendSteps();
    /** A POST /update waits for its answer: do not send the same marks again meanwhile. */
    boolean updateRunning;

    /** Starts a send with these vehicles. */
    void start(List<DataEntry> vehicles, boolean real) {
        queue.clear();
        queue.addAll(vehicles);
        handedIds.clear();
        realRun = real;
        steps.reset();
        sending = true;
    }

    /** Ends the send; the vehicles that were not handled yet stay as they are. */
    void end() {
        queue.clear();
        steps.reset();
        sending = false;
    }
}
