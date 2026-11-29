package net.rolibrt.itp_notifier;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.StringJoiner;

/**
 * The vehicles that a send handed to an SMS app, but that the server did not mark yet. The app saves
 * each one at once, so a mark is not lost when Android stops the app in the middle of a send, or when
 * POST /update fails: the next start of the main screen sends the marks to the server. No SMS is sent
 * again. The ids are in their own file, never in the settings file.
 */
final class PendingMarks {

    static final String PREFS_NAME = "pending_marks";
    private static final String KEY_IDS = "ids";

    private final SharedPreferences prefs;

    PendingMarks(Context context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** The ids, in the order the vehicles were handed to the SMS app. */
    Set<Long> ids() {
        return parse(prefs.getString(KEY_IDS, ""));
    }

    /** Saves the id before the next step of the send (commit: on disk at once). */
    void add(long id) {
        Set<Long> ids = ids();
        if (ids.add(id)) {
            save(ids);
        }
    }

    /** The server marked these vehicles. */
    void remove(Collection<Long> marked) {
        Set<Long> ids = ids();
        if (ids.removeAll(marked)) {
            save(ids);
        }
    }

    // commit(), not apply(): the id must be on disk before Android can stop the app (a few bytes)
    @SuppressLint("ApplySharedPref")
    private void save(Set<Long> ids) {
        prefs.edit().putString(KEY_IDS, format(ids)).commit();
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
