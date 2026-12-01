package net.rolibrt.itp_notifier;

import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * The state of a send. It belongs to the main screen, but it outlives the screen when Android
 * recreates it (a turn of the phone, a change of theme or language, also while the SMS app is open).
 * The new screen goes on with the same send, and POST /update runs once for all its vehicles.
 *
 * <p>The send uses only its own copies of the vehicles, made when it started. A list that loads
 * again during the send (from the same or from another server) only shows checkboxes. The one
 * exception: a vehicle whose number changed in a list of the send's own server, and that the user
 * checks again, gets a copy from that list, so the SMS goes to the number the list shows
 * (takeOutChangedPhones runs only for the send's server).
 */
public class SendSession extends ViewModel {

    boolean sending;
    /** The mode when the send started; a change in Settings applies to the next send. */
    boolean realRun;
    /** The server of the send (PendingMarks.server()): its vehicles are marked there, also when
     *  Settings changes the server during the send. */
    String server;
    /** The POST /update of the send: its server's address, header name and API key at the start. */
    UpdateTarget target;
    /**
     * Copies of the vehicles that the send did not handle yet, as they were at the start. The copies of
     * the vehicles that are taken out stay here until the end of the send, also after next() passed
     * them: checked again, they get their SMS.
     */
    final Queue<DataEntry> queue = new LinkedList<>();
    /** The vehicles of the send that the user unchecked during it: they get no SMS. */
    private final Set<Long> takenOut = new HashSet<>();
    /** The vehicles of the send that a reload or the filter took out (not the user): "skipped". */
    private final Set<Long> skipped = new HashSet<>();
    /**
     * Vehicles of the send whose number a reload changed: a copy with the new number. If the user checks
     * such a vehicle again, the send uses this copy: the SMS goes to the number the list shows.
     */
    private final Map<Long, DataEntry> newNumbers = new HashMap<>();
    /** Vehicles of the send whose number a reload removed: checked again, they still get no SMS. */
    private final Set<Long> numberGone = new HashSet<>();
    /** The number of vehicles at the start of the send. */
    int total;
    /** The vehicles handed to an SMS app: the server marks them as reminded after the last vehicle. */
    final List<Long> handedIds = new ArrayList<>();
    /** When a real send goes on with the next vehicle. */
    final RealSendSteps steps = new RealSendSteps();
    /** The result of the last send while it is on screen, so a rebuilt screen shows it for the rest of its time. */
    String result;
    /** Until when the result shows (SystemClock.uptimeMillis()). */
    long resultUntil;
    /**
     * The order of the list loads and the vehicles of the last update. Here and not in the screen:
     * after a rebuild (a design or language change in Settings) a load that the old screen started is
     * no longer the newest, and the new screen still hides the vehicles that an update of the old
     * screen marked.
     */
    final ListLoads loads = new ListLoads();
    /** The POST /update requests that wait for their answer (the update of a send can overlap with
     *  a retry of older marks). */
    private int updatesRunning;

    /** Starts a send with copies of these vehicles of this server. */
    void start(List<DataEntry> vehicles, boolean real, UpdateTarget target) {
        queue.clear();
        for (DataEntry vehicle : vehicles) {
            queue.add(copy(vehicle));
        }
        takenOut.clear();
        skipped.clear();
        newNumbers.clear();
        numberGone.clear();
        total = vehicles.size();
        handedIds.clear();
        realRun = real;
        this.target = target;
        this.server = target.server;
        steps.reset();
        sending = true;
    }

    /** What the send needs of a vehicle, as it is now: later changes of the list do not reach it. */
    private static DataEntry copy(DataEntry vehicle) {
        return new DataEntry(vehicle.getId(), vehicle.getPhone(), vehicle.getTag(), vehicle.getDate(),
                vehicle.getExpiry(), vehicle.getCreator(), false, vehicle.isExpired(), true, vehicle.getDetails());
    }

    /** The ids of the vehicles that the send did not handle yet (also the ones that are taken out). */
    Set<Long> queuedIds() {
        Set<Long> ids = new HashSet<>();
        for (DataEntry entry : queue) {
            ids.add(entry.getId());
        }
        return ids;
    }

    /**
     * The user checked or unchecked a vehicle of the list of the send's server during the send. An
     * unchecked vehicle of the send gets no SMS; checked again, it gets one (also when the send went
     * past it meanwhile). A vehicle that the send handed out already is no longer in it.
     */
    void userSelected(long id, boolean selected) {
        if (!sending || !queuedIds().contains(id)) {
            return;
        }
        if (selected) {
            if (numberGone.contains(id)) {
                return; // no number to send to (the list does not let the user check it either)
            }
            takenOut.remove(id);
            skipped.remove(id);
            DataEntry withNewNumber = newNumbers.remove(id);
            if (withNewNumber != null) {
                replaceCopy(withNewNumber);
            }
        } else {
            takenOut.add(id);
        }
    }

    /**
     * The list of the send's server shows only these vehicles (for example a filter hides the others,
     * or they are no longer in the list): the vehicles of the send that are not among them are taken
     * out. A vehicle the user cannot see never gets an SMS.
     */
    void takeOutAllBut(Set<Long> visibleIds) {
        if (!sending) {
            return;
        }
        for (Long id : queuedIds()) {
            if (!visibleIds.contains(id)) {
                if (takenOut.add(id)) skipped.add(id);
            }
        }
    }

    /**
     * The list of the send's server loaded again: a vehicle of the send whose phone number is gone or
     * changed there is taken out. The send would otherwise use the old number of its copy. The same
     * number in another form ("0744 ..." and "+40 744 ...") is no change.
     */
    void takeOutChangedPhones(List<DataEntry> listed) {
        if (!sending) {
            return;
        }
        for (DataEntry copy : queue) {
            for (DataEntry entry : listed) {
                if (!entry.getId().equals(copy.getId())) {
                    continue;
                }
                if (Utils.samePhone(entry.getPhone(), copy.getPhone())) {
                    // The number of the copy again (for example a typo fixed on the web): an earlier new
                    // number or "gone" no longer counts, so a re-check sends to the number the list shows
                    newNumbers.remove(copy.getId());
                    numberGone.remove(copy.getId());
                    continue;
                }
                if (takenOut.add(copy.getId())) skipped.add(copy.getId());
                if (Utils.hasPhone(entry.getPhone())) {
                    newNumbers.put(copy.getId(), copy(entry));
                    numberGone.remove(copy.getId());
                } else {
                    numberGone.add(copy.getId());
                    newNumbers.remove(copy.getId());
                }
            }
        }
    }

    /** The send's copy of this vehicle is replaced, in its place in the order. */
    private void replaceCopy(DataEntry replacement) {
        List<DataEntry> copies = new ArrayList<>(queue);
        queue.clear();
        for (DataEntry copy : copies) {
            queue.add(copy.getId().equals(replacement.getId()) ? replacement : copy);
        }
    }

    /**
     * How many vehicles of the send a reload or the filter took out (no longer in the list, hidden,
     * or a phone number gone or changed). The vehicles the user unchecked do not count.
     */
    int skippedCount() {
        return skipped.size();
    }

    /** Whether the send will still handle this vehicle: the list of its server shows it as checked. */
    boolean willSend(long id) {
        return sending && queuedIds().contains(id) && !takenOut.contains(id);
    }

    /**
     * The next copy to handle, or null at the end. A copy is handed out once: it leaves the queue. The
     * copies of the vehicles that are taken out are passed, but they stay in the queue in their place:
     * checked again later, they still get their SMS. The send ends when only such copies are left.
     */
    DataEntry next() {
        Iterator<DataEntry> copies = queue.iterator();
        while (copies.hasNext()) {
            DataEntry copy = copies.next();
            if (!takenOut.contains(copy.getId())) {
                copies.remove();
                return copy;
            }
        }
        return null;
    }

    /**
     * A bar closed the result of a send (read or timed out): forget it, but only if it is still that
     * result. The exit animation of an older bar can end after a newer result was stored.
     */
    void resultClosed(String text, long until) {
        if (text != null && text.equals(result) && until == resultUntil) {
            result = null;
        }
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
        takenOut.clear();
        skipped.clear();
        newNumbers.clear();
        numberGone.clear();
        steps.reset();
        sending = false;
    }
}
