package net.rolibrt.itp_notifier;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The order of the list loads of the main screen. An answer is shown only if no newer load started
 * after it: a slow answer, read by the server before an update, must not bring back vehicles that the
 * update marked. The ids of the last update stay hidden until a load that started after it is shown.
 * No Android code.
 */
final class ListLoads {

    private int started;
    private final Set<Long> marked = new HashSet<>();
    private String markedServer;
    private int startedBeforeMark;

    /** A load starts; its number goes with its answer. */
    int start() {
        return ++started;
    }

    /** Whether this load is the newest one: only its answer (or failure) counts. */
    boolean isNewest(int load) {
        return load == started;
    }

    /** The server marked these vehicles (POST /update succeeded). */
    void marked(String server, Collection<Long> ids) {
        if (!server.equals(markedServer)) {
            marked.clear();
            markedServer = server;
        }
        marked.addAll(ids);
        startedBeforeMark = started;
    }

    /**
     * The ids to hide from the answer of this load of this server: the vehicles of the last update,
     * if the load started before it. The answer of a load that started after the update forgets them.
     */
    Set<Long> hiddenFor(int load, String server) {
        if (!server.equals(markedServer)) {
            return Collections.emptySet();
        }
        if (load > startedBeforeMark) {
            marked.clear(); // this answer was read after the update: the server no longer lists them
            return Collections.emptySet();
        }
        return new HashSet<>(marked);
    }
}
