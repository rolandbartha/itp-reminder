package net.rolibrt.itp_notifier;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.intent.Intents.intended;
import static androidx.test.espresso.intent.Intents.intending;
import static androidx.test.espresso.intent.Intents.times;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasData;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.intent.Intents;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * The main screen against a fake server (MockWebServer on the device): the new design, the
 * filters, the Call button, test and real sends, and the classic look when the switch is off.
 */
@RunWith(AndroidJUnit4.class)
public class MainScreenTest {

    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private MockWebServer server;
    private SharedPreferences prefs;

    @Before
    public void startTheFakeServer() throws IOException {
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @NonNull
            @Override
            public MockResponse dispatch(@NonNull RecordedRequest request) {
                requests.add(request);
                if ("GET".equals(request.getMethod()) && "/api/entries".equals(request.getPath())) {
                    return new MockResponse().addHeader("Content-Type", "application/json").setBody(entriesJson());
                }
                if ("POST".equals(request.getMethod()) && "/api/update".equals(request.getPath())) {
                    return new MockResponse().setBody("{}");
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        server.start();

        prefs = ApplicationProvider.getApplicationContext()
                .getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear()
                .putString(SettingsActivity.KEY_API_URL, server.url("/api").toString())
                .putString(SettingsActivity.KEY_API_HEADER, "X-API-KEY")
                .putString(SettingsActivity.KEY_API_KEY, "secret-key")
                .commit();

        Intents.init();
        // The phone and SMS apps do not open in tests; the intents are recorded and checked. Stub only
        // these two: ActivityScenario starts its own helper activity, which must not be stubbed.
        intending(anyOf(hasAction(Intent.ACTION_DIAL), hasAction(Intent.ACTION_SENDTO)))
                .respondWith(new Instrumentation.ActivityResult(Activity.RESULT_OK, null));
    }

    @After
    public void stopTheFakeServer() throws IOException {
        Intents.release();
        server.shutdown();
        prefs.edit().clear().commit();
    }

    /** Three due vehicles: today, in 4 days (with notes), in 9 days. */
    private static String entriesJson() {
        try {
            JSONArray entries = new JSONArray();
            entries.put(entry(1, "BH 07 RTX", "+40723555019", 0, null));
            entries.put(entry(2, "BH 12 KLM", "+40 744 123 456", 4, "Dacia Logan, blue."));
            entries.put(entry(3, "BH 99 TUR", "+40741909330", 9, null));
            return entries.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JSONObject entry(long id, String tag, String phone, int daysLeft, String details) throws JSONException {
        LocalDate expiry = LocalDate.now().plusDays(daysLeft);
        return new JSONObject()
                .put("id", id).put("tag", tag).put("phone", phone)
                .put("date", expiry.minusYears(1).toString()).put("expiry", expiry.toString())
                .put("creator", "maria").put("reminded", false).put("expired", false)
                .put("details", details == null ? JSONObject.NULL : details);
    }

    /** The list loads over HTTP in the background; wait until the vehicle is on screen. */
    private static void waitForVehicle(String plate) {
        long end = SystemClock.uptimeMillis() + 10_000;
        while (true) {
            try {
                onView(withText(plate)).check(matches(isDisplayed()));
                return;
            } catch (Throwable notYet) {
                if (SystemClock.uptimeMillis() > end) {
                    throw notYet;
                }
                SystemClock.sleep(100);
            }
        }
    }

    private RecordedRequest waitForPost(long millis) {
        long end = SystemClock.uptimeMillis() + millis;
        while (SystemClock.uptimeMillis() < end) {
            for (RecordedRequest request : requests) {
                if ("POST".equals(request.getMethod())) {
                    return request;
                }
            }
            SystemClock.sleep(100);
        }
        return null;
    }

    private static ActivityScenario<MainActivity> openMainScreen() {
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        waitForVehicle("BH 12 KLM");
        return scenario;
    }

    @Test
    public void theNewDesignShowsTheVehiclesAsCards() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen()) {
            onView(withId(R.id.titleCount)).check(matches(withText("3")));
            onView(withText("Today")).check(matches(isDisplayed()));
            onView(withText("4 days")).check(matches(isDisplayed()));
            onView(withText("Dacia Logan, blue.")).check(matches(isDisplayed()));
            onView(withId(R.id.sendAllButton)).check(matches(withText("Test send (0)")));
        }
    }

    @Test
    public void callOpensThePhoneAppWithTheNumber() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen()) {
            onView(withContentDescription("Call BH 12 KLM")).perform(click());

            intended(allOf(hasAction(Intent.ACTION_DIAL), hasData(Uri.parse("tel:+40744123456"))));
        }
    }

    @Test
    public void theTodayFilterHidesLaterVehiclesAndClearsTheirSelection() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen()) {
            onView(withContentDescription("Select BH 12 KLM")).perform(click());
            onView(withId(R.id.sendAllButton)).check(matches(withText("Test send (1)")));

            onView(withId(R.id.filterToday)).perform(click());

            onView(withText("BH 07 RTX")).check(matches(isDisplayed()));
            onView(withText("BH 12 KLM")).check(doesNotExist());
            onView(withId(R.id.sendAllButton)).check(matches(withText("Test send (0)")));
        }
    }

    @Test
    public void aTestSendOpensNoSmsAppAndTellsTheServerNothing() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen()) {
            onView(withContentDescription("Select BH 12 KLM")).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withText("Test mode: no SMS is sent and no vehicle is marked as reminded.")).check(matches(isDisplayed()));

            onView(withId(R.id.sheetConfirm)).perform(click());
            SystemClock.sleep(2500); // the test send handles one vehicle per second

            intended(hasAction(Intent.ACTION_SENDTO), times(0));
            assertEquals("no update request", null, waitForPost(0));
        }
    }

    @Test
    public void aRealSendOpensTheSmsAppAndMarksTheVehicleAfterTheReturn() {
        prefs.edit().putBoolean(SettingsActivity.KEY_SMS_SERVICE, true).commit();
        Context context = ApplicationProvider.getApplicationContext();
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(), Manifest.permission.SEND_SMS);

        try (ActivityScenario<MainActivity> scenario = openMainScreen()) {
            onView(withContentDescription("Select BH 12 KLM")).perform(click());
            onView(withId(R.id.sendAllButton)).check(matches(withText("Send SMS (1)"))).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40 744 123 456")),
                    hasExtra(equalTo("sms_body"), containsString("BH 12 KLM"))));

            // The app marks the vehicle only after the screen was paused and resumed (the return from
            // the SMS app). Espresso-Intents answers the SMS intent at once, which can already pause
            // and resume the screen; if it did not, simulate the return.
            if (waitForPost(2000) == null) {
                scenario.moveToState(Lifecycle.State.STARTED);
                scenario.moveToState(Lifecycle.State.RESUMED);
            }

            RecordedRequest update = waitForPost(5000);
            assertTrue("update request after the return", update != null);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
        }
    }

    private long postCount() {
        return requests.stream().filter(request -> "POST".equals(request.getMethod())).count();
    }

    @Test
    public void theClassicLookIsUsedWhenTheNewDesignIsOff() {
        prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, false).commit();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            waitForVehicle("Id: 2");
            onView(withId(R.id.titleCount)).check(doesNotExist());
            onView(withId(R.id.sendAllButton)).check(matches(withText("Test send")));
        }
    }

    @Test
    public void theSettingsSwitchTurnsTheNewDesignOff() {
        try (ActivityScenario<SettingsActivity> ignored = ActivityScenario.launch(SettingsActivity.class)) {
            onView(withId(R.id.designSwitch)).check(matches(isChecked())).perform(scrollTo(), click());
            onView(withId(R.id.btnSaveSettings)).perform(click());
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();

        assertFalse(prefs.getBoolean(DisplaySettings.KEY_NEW_DESIGN, true));
        assertEquals("secret-key", prefs.getString(SettingsActivity.KEY_API_KEY, null));
    }

    @Test
    public void theDaysLeftUseThePluralsOfEachLanguage() {
        Context english = withLocale(Locale.ENGLISH);
        assertEquals("Today", ClarityEntryAdapter.daysLabel(english, 0));
        assertEquals("1 day", ClarityEntryAdapter.daysLabel(english, 1));
        assertEquals("4 days", ClarityEntryAdapter.daysLabel(english, 4));
        assertEquals("Expired 3 days ago", ClarityEntryAdapter.daysLabel(english, -3));

        Context romanian = withLocale(new Locale("ro"));
        assertEquals("1 zi", ClarityEntryAdapter.daysLabel(romanian, 1));
        assertEquals("5 zile", ClarityEntryAdapter.daysLabel(romanian, 5));
        assertEquals("20 de zile", ClarityEntryAdapter.daysLabel(romanian, 20));

        assertEquals("4 nap", ClarityEntryAdapter.daysLabel(withLocale(new Locale("hu")), 4));
    }

    private static Context withLocale(Locale locale) {
        Configuration configuration = new Configuration(
                ApplicationProvider.getApplicationContext().getResources().getConfiguration());
        configuration.setLocale(locale);
        return ApplicationProvider.getApplicationContext().createConfigurationContext(configuration);
    }
}
