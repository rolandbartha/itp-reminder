package net.rolibrt.itp_notifier;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assume.assumeFalse;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import android.os.SystemClock;

import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.LocaleManagerCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.Locale;

/** The app language on a device: the texts follow it, and the picker in Settings changes it. */
@RunWith(AndroidJUnit4.class)
public class LanguageTest {

    @Before
    public void validSettings() {
        TestVariant.requireTestApp(); // before the first change to the settings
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

    /**
     * Android 13+: the system changes the app's configuration a moment later, and screens opened
     * before that use the old language, so wait for it. Below 13, AppCompat applies the language
     * itself to every screen it creates from now on (the application configuration does not change),
     * so there is nothing to wait for.
     */
    private static void waitForAppLanguage(AppLanguage language) {
        if (language == AppLanguage.SYSTEM || Build.VERSION.SDK_INT < 33) {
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
    public void theSmsDateKeepsThePhoneFormatInAnotherAppLanguage() {
        Context context = ApplicationProvider.getApplicationContext();
        Locale phone = LocaleManagerCompat.getSystemLocales(context).get(0);
        assumeFalse("needs a phone language other than Hungarian", "hu".equals(phone.getLanguage()));
        LocalDate date = LocalDate.of(2026, 12, 2);

        setLanguage(AppLanguage.HUNGARIAN);

        String smsDate = Utils.smsDates(context).format(date);
        assertEquals(Utils.dateFormatter(phone).format(date), smsDate);
        assertNotEquals(Utils.dateFormatter(new Locale("hu")).format(date), smsDate);
    }

    /** The text of a resource in another language. */
    private static String text(Locale locale, int id) {
        Context context = ApplicationProvider.getApplicationContext();
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(locale);
        return context.createConfigurationContext(configuration).getString(id);
    }

    @Test
    public void savingThemeAndLanguageTogetherTranslatesTheWholeMainScreen() {
        setLanguage(AppLanguage.ENGLISH);
        Locale hungarian = new Locale("hu");
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.titleText)).check(matches(withText(text(Locale.ENGLISH, R.string.clarity_title))));
            onView(withId(R.id.button_settings)).perform(click());

            // One Save with a new theme and a new language
            onView(withId(R.id.themeDark)).perform(scrollTo(), click());
            onView(withId(R.id.languageRow)).perform(scrollTo(), click());
            onView(withText("Magyar")).perform(click());
            onView(withId(R.id.btnSaveSettings)).perform(click());

            // Every text of the main screen is in the new language, also the title from the layout
            String title = text(hungarian, R.string.clarity_title);
            String selectAll = text(hungarian, R.string.select_all);
            long end = SystemClock.uptimeMillis() + 10_000;
            while (true) {
                try {
                    onView(withId(R.id.selectAllButton)).check(matches(withText(selectAll)));
                    onView(withId(R.id.titleText)).check(matches(withText(title)));
                    break;
                } catch (Throwable notYet) {
                    if (SystemClock.uptimeMillis() > end) {
                        throw notYet;
                    }
                    SystemClock.sleep(100);
                }
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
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
