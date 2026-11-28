package net.rolibrt.itp_notifier;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;

import android.app.LocaleManager;
import android.content.Context;
import android.os.Build;
import android.os.LocaleList;
import android.os.SystemClock;

import androidx.annotation.RequiresApi;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Locale;

/** The app language on a device: the texts follow it, and the picker in Settings changes it. */
@RunWith(AndroidJUnit4.class)
public class LanguageTest {

    @Before
    public void validSettings() {
        ApplicationProvider.getApplicationContext()
                .getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear()
                .putString(SettingsActivity.KEY_API_URL, "https://server.test/api")
                .putString(SettingsActivity.KEY_API_KEY, "secret-key")
                .commit();
    }

    @After
    public void followThePhoneLanguageAgain() {
        setLanguage(AppLanguage.SYSTEM);
        ApplicationProvider.getApplicationContext()
                .getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit();
    }

    /**
     * On Android 13+ AppCompat reaches the system's LocaleManager only through an open AppCompat
     * screen. The app changes the language from SettingsActivity, so that works; a test without an
     * open screen uses LocaleManager directly.
     */
    private static void setLanguage(AppLanguage language) {
        if (Build.VERSION.SDK_INT >= 33) {
            localeManager().setApplicationLocales(LocaleList.forLanguageTags(language.tag()));
        } else {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(language::apply);
        }
        waitForAppLanguage(language);
    }

    /** The system changes the app's configuration a moment later; screens opened before that use the old language. */
    private static void waitForAppLanguage(AppLanguage language) {
        if (language == AppLanguage.SYSTEM) {
            return;
        }
        long end = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < end) {
            Locale locale = ApplicationProvider.getApplicationContext().getResources().getConfiguration().getLocales().get(0);
            if (locale.getLanguage().equals(language.tag())) {
                return;
            }
            SystemClock.sleep(50);
        }
        throw new AssertionError("The app language did not change to " + language);
    }

    private static AppLanguage currentLanguage() {
        return Build.VERSION.SDK_INT >= 33
                ? AppLanguage.fromTags(localeManager().getApplicationLocales().toLanguageTags())
                : AppLanguage.current();
    }

    @RequiresApi(33)
    private static LocaleManager localeManager() {
        return ApplicationProvider.getApplicationContext().getSystemService(LocaleManager.class);
    }

    /** Changes the language while the screen is open, as Settings does; AppCompat recreates the screen. */
    private static void switchTo(ActivityScenario<SettingsActivity> scenario, AppLanguage language) {
        scenario.onActivity(activity -> language.apply());
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    /** The recreated screen appears a moment after the switch; retry for up to 5 seconds. */
    private static void assertSettingsTexts(String save, String display) {
        long end = SystemClock.uptimeMillis() + 5000;
        while (true) {
            try {
                onView(withId(R.id.btnSaveSettings)).check(matches(withText(save)));
                onView(withText(display)).check(matches(withText(display)));
                return;
            } catch (Throwable notYet) {
                if (SystemClock.uptimeMillis() > end) {
                    throw notYet;
                }
                SystemClock.sleep(100);
            }
        }
    }

    @Test
    public void theTextsFollowTheAppLanguage() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            switchTo(scenario, AppLanguage.ROMANIAN);
            assertSettingsTexts("Salvează", "Afișare");

            switchTo(scenario, AppLanguage.HUNGARIAN);
            assertSettingsTexts("Mentés", "Megjelenés");

            switchTo(scenario, AppLanguage.ENGLISH);
            assertSettingsTexts("Save", "Display");
        }
    }

    @Test
    public void thePickerChangesTheLanguageOnSave() {
        setLanguage(AppLanguage.ENGLISH);
        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.languageValue)).check(matches(withText("English")));
            onView(withId(R.id.languageRow)).perform(scrollTo(), click());
            onView(withText("Magyar")).perform(click());
            onView(withId(R.id.languageValue)).check(matches(withText("Magyar")));
            assertEquals("not applied before Save", AppLanguage.ENGLISH, currentLanguage());

            onView(withId(R.id.btnSaveSettings)).perform(click());
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();

        assertEquals(AppLanguage.HUNGARIAN, currentLanguage());
    }
}
