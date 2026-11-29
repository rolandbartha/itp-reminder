package net.rolibrt.itp_notifier;

import android.content.SharedPreferences;

/**
 * Where and how POST /update goes: the address, the header name and the API key from Settings at one
 * moment, and the server name of the marks (PendingMarks.server()). A send takes it when it starts, so
 * its update goes to its own server with that server's key, also when Settings changes meanwhile.
 */
final class UpdateTarget {

    /** The name of the server for PendingMarks. */
    final String server;
    /** The POST /update address. */
    final String url;
    final String header;
    final String key;

    UpdateTarget(String apiUrl, String header, String key) {
        this.server = PendingMarks.server(apiUrl);
        this.url = apiUrl + "/update";
        this.header = header;
        this.key = key;
    }

    /** The same address, header name and key: Settings did not change in between. */
    @Override
    public boolean equals(Object other) {
        if (!(other instanceof UpdateTarget)) {
            return false;
        }
        UpdateTarget that = (UpdateTarget) other;
        return url.equals(that.url) && header.equals(that.header) && key.equals(that.key);
    }

    @Override
    public int hashCode() {
        return (url.hashCode() * 31 + header.hashCode()) * 31 + key.hashCode();
    }

    /** The server in Settings now. */
    static UpdateTarget fromSettings(SharedPreferences settings) {
        return new UpdateTarget(
                settings.getString(SettingsActivity.KEY_API_URL, SettingsActivity.VALUE_API_URL),
                settings.getString(SettingsActivity.KEY_API_HEADER, SettingsActivity.VALUE_API_HEADER),
                settings.getString(SettingsActivity.KEY_API_KEY, ""));
    }
}
