package net.rolibrt.itp_notifier;

import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * The state of a send. It belongs to the main screen, but it outlives the screen when Android
 * recreates it (a turn of the phone, a change of theme or language, also while the SMS app is open).
 * The new screen goes on with the same send, and POST /update runs once for all its vehicles.
 */
public class SendSession extends ViewModel {

    boolean sending;
    /** The mode when the send started; a change in Settings applies to the next send. */
    boolean realRun;
    /** The server of the send (PendingMarks.server()): its vehicles are marked there, also when
     *  Settings changes the server during the send. */
    String server;
    /** The vehicles that the send did not handle yet. */
    final Queue<DataEntry> queue = new LinkedList<>();
    /** The number of vehicles at the start of the send. */
    int total;
    /** The vehicles handed to an SMS app: the server marks them as reminded after the last vehicle. */
    final List<Long> handedIds = new ArrayList<>();
    /** When a real send goes on with the next vehicle. */
    final RealSendSteps steps = new RealSendSteps();
    /** The POST /update requests that wait for their answer (the update of a send can overlap with
     *  a retry of older marks). */
    private int updatesRunning;

    /** Starts a send with these vehicles of this server. */
    void start(List<DataEntry> vehicles, boolean real, String server) {
        queue.clear();
        queue.addAll(vehicles);
        total = vehicles.size();
        handedIds.clear();
        realRun = real;
        this.server = server;
        steps.reset();
        sending = true;
    }

    /** The ids of the vehicles that the send did not handle yet. */
    Set<Long> queuedIds() {
        Set<Long> ids = new HashSet<>();
        for (DataEntry entry : queue) {
            ids.add(entry.getId());
        }
        return ids;
    }

    /** A POST /update starts. */
    void updateStarted() {
        updatesRunning++;
    }

    /** A POST /update got its answer (or failed). */
    void updateEnded() {
        if (updatesRunning > 0) {
            updatesRunning--;
        }
    }

    /** Whether a POST /update waits for its answer: do not send the same marks again meanwhile. */
    boolean updateRunning() {
        return updatesRunning > 0;
    }

    /** Ends the send; the vehicles that were not handled yet stay as they are. */
    void end() {
        queue.clear();
        steps.reset();
        sending = false;
    }
}
