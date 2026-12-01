package net.rolibrt.itp_notifier;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

import okhttp3.HttpUrl;

/**
 * The vehicles that a send handed to an SMS app, but that the server did not mark yet. The app saves
 * each one at once, so a mark is not lost when Android stops the app in the middle of a send, or when
 * POST /update fails: a later start of the main screen sends the marks to the server. No SMS is sent
 * again. The ids are in their own file, never in the settings file.
 *
 * <p>The ids belong to the server of the send (its POST /update address): vehicle 2 of another server
 * is another vehicle. The marks wait while the app uses another server, and go out when it uses that
 * server again.
 */
final class PendingMarks {

    static final String PREFS_NAME = "pending_marks";
    private static final String IDS_KEY_PREFIX = "ids@"; // + the name of the server (server())
    // Earlier builds of release 1.2: all ids under one key, posted to the server in Settings
    private static final String OLD_IDS_KEY = "ids";
    private static final String UPDATE_PATH = "/update";
    // How far the running real send came; removed when it ends. Still there at a start of the app:
    // Android stopped the app during that send.
    private static final String SEND_HANDED = "send_handed";
    private static final String SEND_TOTAL = "send_total";

    private final SharedPreferences prefs;

    PendingMarks(Context context) {
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
    }

    PendingMarks(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    /**
     * Moves the marks that earlier builds of release 1.2 saved to the names of today, once:
     * <ul>
     * <li>"ids" (one list for every server): those builds always posted it to the server in
     * Settings, so it goes to that server;</li>
     * <li>"ids@" + a full POST /update address (with the scheme): to the name of that server now.</li>
     * </ul>
     * Ids already waiting under the new name stay; nothing is lost and no id counts twice.
     */
    void migrate(String currentServer) {
        Map<String, ?> all = prefs.getAll();
        for (Map.Entry<String, ?> saved : all.entrySet()) {
            String key = saved.getKey();
            if (!(saved.getValue() instanceof String)) {
                continue;
            }
            String target;
            if (OLD_IDS_KEY.equals(key)) {
                target = currentServer;
            } else if (key.startsWith(IDS_KEY_PREFIX)) {
                String name = key.substring(IDS_KEY_PREFIX.length());
                target = name.endsWith(UPDATE_PATH)
                        ? server(name.substring(0, name.length() - UPDATE_PATH.length())) : name;
                if (target.equals(name)) {
                    continue; // already a name of today
                }
            } else {
                continue;
            }
            Set<Long> ids = ids(target);
            ids.addAll(parse((String) saved.getValue()));
            save(target, ids);
            remove(key);
        }
    }

    @SuppressLint("ApplySharedPref")
    private void remove(String key) {
        prefs.edit().remove(key).commit();
    }

    /**
     * The name of the server of an API base URL: host, port and path of its POST /update address, as
     * OkHttp normalizes them. Slashes at the end of the base URL and the scheme do not count
     * ("HTTP://Host:80/api/" and "https://host/api" are the same server); a default port (80, 443) is
     * left out. The path keeps its case. An address that OkHttp cannot read stays as it is.
     */
    static String server(String apiUrl) {
        String base = apiUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String update = base + "/update";
        HttpUrl url = HttpUrl.parse(update);
        if (url == null) {
            return update;
        }
        boolean defaultPort = url.port() == HttpUrl.defaultPort(url.scheme());
        return url.host() + (defaultPort ? "" : ":" + url.port()) + url.encodedPath();
    }

    /** The ids that wait for this server, in the order the vehicles were handed to the SMS app. */
    Set<Long> ids(String server) {
        return parse(prefs.getString(IDS_KEY_PREFIX + server, ""));
    }

    /** Saves the id before the next step of the send. */
    void add(String server, long id) {
        Set<Long> ids = ids(server);
        if (ids.add(id)) {
            save(server, ids);
        }
    }

    /** The server marked these vehicles. */
    void remove(String server, Collection<Long> marked) {
        Set<Long> ids = ids(server);
        if (ids.removeAll(marked)) {
            save(server, ids);
        }
    }

    /** A real send handed this many of its vehicles to an SMS app so far. */
    @SuppressLint("ApplySharedPref") // on disk at once, as the ids
    void sendProgress(int handed, int total) {
        prefs.edit().putInt(SEND_HANDED, handed).putInt(SEND_TOTAL, total).commit();
    }

    /** The send ended (also in test mode, or without an SMS app). */
    @SuppressLint("ApplySharedPref")
    void sendEnded() {
        prefs.edit().remove(SEND_HANDED).remove(SEND_TOTAL).commit();
    }

    /**
     * A real send that did not end, because Android stopped the app during it: {handed, total}, or
     * null. Forgets it, so the user sees it once.
     */
    int[] takeStoppedSend() {
        if (!prefs.contains(SEND_TOTAL)) {
            return null;
        }
        int[] stopped = {prefs.getInt(SEND_HANDED, 0), prefs.getInt(SEND_TOTAL, 0)};
        sendEnded();
        return stopped;
    }

    // commit(), not apply(): the id must be on disk before Android can stop the app (a few bytes)
    @SuppressLint("ApplySharedPref")
    private void save(String server, Set<Long> ids) {
        SharedPreferences.Editor editor = prefs.edit();
        if (ids.isEmpty()) {
            editor.remove(IDS_KEY_PREFIX + server);
        } else {
            editor.putString(IDS_KEY_PREFIX + server, format(ids));
        }
        editor.commit();
    }

    /** "2,3" → [2, 3]; a part that is not a number is left out. */
    static Set<Long> parse(String text) {
        Set<Long> ids = new LinkedHashSet<>();
        if (text == null) {
            return ids;
        }
        for (String part : text.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException notAnId) {
                // empty text or a damaged entry: nothing to mark
            }
        }
        return ids;
    }

    static String format(Collection<Long> ids) {
        StringJoiner text = new StringJoiner(",");
        for (Long id : ids) {
            text.add(String.valueOf(id));
        }
        return text.toString();
    }
}
