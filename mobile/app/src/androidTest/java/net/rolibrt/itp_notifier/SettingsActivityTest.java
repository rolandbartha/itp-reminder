package net.rolibrt.itp_notifier;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The settings screen on a device: display settings, the connection section and saving. */
@RunWith(AndroidJUnit4.class)
public class SettingsActivityTest {

    private SharedPreferences prefs;

    @Before
    public void savedSettingsOfAnOlderVersion() {
        TestVariant.requireTestApp(); // before the first change to the settings
        prefs = ApplicationProvider.getApplicationContext()
                .getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear()
                .putString(SettingsActivity.KEY_API_URL, "https://server.test/api")
                .putString(SettingsActivity.KEY_API_HEADER, "X-ITP-KEY")
                .putString(SettingsActivity.KEY_API_KEY, "secret-key")
                .putString(SettingsActivity.KEY_SMS_TEXT, "ITP {TAG} expires {DATE}")
                .putBoolean(SettingsActivity.KEY_SMS_SERVICE, true)
                .commit();
    }

    @After
    public void followTheSystemThemeAgain() {
        prefs.edit().clear().commit();
        setNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    private static void setNightMode(int mode) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(mode));
    }

    @Test
    public void theConnectionRowSummarisesTheServerAndShowsTheFieldsOnATap() {
        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.connectionSummary)).check(matches(withText("server.test · X-ITP-KEY")));
            onView(withId(R.id.connectionFields)).check(matches(not(isDisplayed())));

            onView(withId(R.id.connectionRow)).perform(scrollTo(), click());

            onView(withId(R.id.editApiUrl)).check(matches(withText("https://server.test/api")));
            onView(withId(R.id.editApiKey)).check(matches(withText("secret-key")));
        }
    }

    @Test
    public void withoutAnApiKeyTheServerFieldsAreOpenAtOnce() {
        prefs.edit().remove(SettingsActivity.KEY_API_KEY).commit();

        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.editApiKey)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    @Test
    public void theSavedThemeIsSelected() {
        prefs.edit().putString(DisplaySettings.KEY_THEME, "light").commit();

        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.themeLight)).check(matches(isChecked()));
            onView(withId(R.id.themeSystem)).check(matches(not(isChecked())));
        }
    }

    @Test
    public void savingADarkThemeKeepsEveryOtherSetting() {
        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.themeDark)).perform(click());
            onView(withId(R.id.btnSaveSettings)).perform(click());
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();

        assertEquals("dark", prefs.getString(DisplaySettings.KEY_THEME, null));
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode());
        assertEquals("https://server.test/api", prefs.getString(SettingsActivity.KEY_API_URL, null));
        assertEquals("X-ITP-KEY", prefs.getString(SettingsActivity.KEY_API_HEADER, null));
        assertEquals("secret-key", prefs.getString(SettingsActivity.KEY_API_KEY, null));
        assertEquals("ITP {TAG} expires {DATE}", prefs.getString(SettingsActivity.KEY_SMS_TEXT, null));
        assertTrue(prefs.getBoolean(SettingsActivity.KEY_SMS_SERVICE, false));
    }

    @Test
    public void anInvalidHeaderNameIsNotSavedAndTheFieldsStayOpen() {
        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.connectionRow)).perform(scrollTo(), click());
            onView(withId(R.id.editApiHeader)).perform(scrollTo(), replaceText("X API KEY"), closeSoftKeyboard());
            onView(withId(R.id.themeDark)).perform(scrollTo(), click());

            onView(withId(R.id.btnSaveSettings)).perform(click());

            onView(withId(R.id.editApiHeader)).check(matches(isDisplayed()));
        }
        assertEquals("X-ITP-KEY", prefs.getString(SettingsActivity.KEY_API_HEADER, null));
        assertFalse(prefs.contains(DisplaySettings.KEY_THEME));
    }

    @Test
    public void theAppAppliesTheSavedThemeWhenItStarts() {
        // The manifest must name ItpNotifierApp, or the saved theme is never applied at start
        assertTrue(ApplicationProvider.getApplicationContext() instanceof ItpNotifierApp);
        prefs.edit().putString(DisplaySettings.KEY_THEME, "dark").commit();

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                DisplaySettings.applyTheme(ApplicationProvider.getApplicationContext()));

        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode());
    }
}
