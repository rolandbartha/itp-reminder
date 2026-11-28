package net.rolibrt.itp_notifier;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

/**
 * The app's language. SYSTEM follows the phone. AppCompat saves the choice: the system keeps it on
 * Android 13 and newer, and AppCompat keeps it in app storage on older versions (autoStoreLocales in
 * the manifest).
 */
public enum AppLanguage {
    SYSTEM("", R.string.language_system),
    ENGLISH("en", R.string.language_english),
    ROMANIAN("ro", R.string.language_romanian),
    HUNGARIAN("hu", R.string.language_hungarian);

    private final String tag;
    @StringRes
    private final int label;

    AppLanguage(String tag, @StringRes int label) {
        this.tag = tag;
        this.label = label;
    }

    /** The BCP 47 language tag; empty for SYSTEM. */
    public String tag() {
        return tag;
    }

    @StringRes
    public int label() {
        return label;
    }

    /** The language for a list of language tags ("ro", "hu-HU,en"); no or an unknown language is SYSTEM. */
    public static AppLanguage fromTags(@Nullable String languageTags) {
        if (languageTags == null || languageTags.trim().isEmpty()) {
            return SYSTEM;
        }
        String language = languageTags.split(",")[0].trim().split("[-_]")[0].toLowerCase(Locale.ROOT);
        for (AppLanguage appLanguage : values()) {
            if (appLanguage != SYSTEM && appLanguage.tag.equals(language)) {
                return appLanguage;
            }
        }
        return SYSTEM;
    }

    /** The language the app uses now. */
    public static AppLanguage current() {
        return fromTags(AppCompatDelegate.getApplicationLocales().toLanguageTags());
    }

    /** Switches the app to this language. AppCompat recreates the open screens. */
    public void apply() {
        AppCompatDelegate.setApplicationLocales(this == SYSTEM
                ? LocaleListCompat.getEmptyLocaleList()
                : LocaleListCompat.forLanguageTags(tag));
    }
}
