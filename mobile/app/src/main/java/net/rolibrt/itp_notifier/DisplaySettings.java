package net.rolibrt.itp_notifier;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * How the app looks on this phone. The choices are saved in the same "app_settings" file as the
 * server settings, under their own keys, so saving them never changes the other settings.
 */
public final class DisplaySettings {

    public static final String KEY_THEME = "display_theme";
    public static final String KEY_NEW_DESIGN = "display_new_design";

    public enum Theme {
        SYSTEM("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO),
        DARK("dark", AppCompatDelegate.MODE_NIGHT_YES);

        private final String value;
        private final int nightMode;

        Theme(String value, int nightMode) {
            this.value = value;
            this.nightMode = nightMode;
        }

        /** The text saved in the settings file. */
        public String value() {
            return value;
        }

        /** The AppCompatDelegate night mode for this theme. */
        public int nightMode() {
            return nightMode;
        }

        /** The theme for a saved value. A missing or unknown value means "follow the system". */
        public static Theme fromValue(@Nullable String value) {
            for (Theme theme : values()) {
                if (theme.value.equals(value)) {
                    return theme;
                }
            }
            return SYSTEM;
        }
    }

    private DisplaySettings() {
    }

    public static Theme theme(Context context) {
        return Theme.fromValue(prefs(context).getString(KEY_THEME, null));
    }

    /** The new design ("Clarity") is on unless the user turned it off. */
    public static boolean newDesign(Context context) {
        return prefs(context).getBoolean(KEY_NEW_DESIGN, true);
    }

    /**
     * Gives a screen the Clarity theme when the new design is on. Call it before super.onCreate().
     *
     * @return whether the screen uses the new design
     */
    public static boolean applyDesign(Activity activity) {
        boolean newDesign = newDesign(activity);
        if (newDesign) {
            activity.setTheme(R.style.Theme_ITPNotifier_Clarity);
        }
        return newDesign;
    }

    /**
     * Applies the saved theme. The app calls it when it starts, before the first screen is
     * created, so a screen never shows in the wrong colours first.
     */
    public static void applyTheme(Context context) {
        AppCompatDelegate.setDefaultNightMode(theme(context).nightMode());
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
    }
}
