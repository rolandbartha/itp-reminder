package net.rolibrt.itp_notifier;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeDown;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.intent.Intents.intended;
import static androidx.test.espresso.intent.Intents.intending;
import static androidx.test.espresso.intent.Intents.times;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasData;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility.VISIBLE;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.text.Layout;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.Espresso;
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
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * The main screen against a fake server (MockWebServer on the device): the new design, the
 * filters, the Call button, test and real sends, and the classic look when the switch is off.
 * Texts come from the app's resources, so the test runs in any phone language.
 */
@RunWith(AndroidJUnit4.class)
public class MainScreenTest {

    private static final int MANY = 30;

    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private MockWebServer server;
    private SharedPreferences prefs;
    /** What GET /api/entries answers; null = a server error. */
    private volatile String entriesBody = threeVehicles();
    /** The status code of POST /api/update. */
    private volatile int updateCode = 200;
    /** How long the answers of GET /api/entries and POST /api/update take. */
    private volatile long entriesDelayMillis, updateDelayMillis;
    /** When set, POST /api/update answers only after this opens (at most 20 s). */
    private volatile CountDownLatch updateAnswer;
    /** The texts of the toasts since recordToasts(). */
    private final List<String> toasts = new CopyOnWriteArrayList<>();

    @Before
    public void startTheFakeServer() throws IOException {
        TestVariant.requireTestApp(); // before the first change to the settings
        pendingMarks().edit().clear().commit();
        server = fakeServer(requests, () -> entriesBody);

        prefs = context().getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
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
        InstrumentationRegistry.getInstrumentation().getUiAutomation().setOnAccessibilityEventListener(null);
        MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
        MainActivity.smsUriScheme = MainActivity.SMS_URI_SCHEME;
        Intents.release();
        if (updateAnswer != null) {
            updateAnswer.countDown(); // a failed test can leave an update waiting
        }
        server.shutdown();
        prefs.edit().clear().commit();
        pendingMarks().edit().clear().commit();
    }

    /** A started fake server that answers with these entries and updateCode, and records its requests. */
    private MockWebServer fakeServer(List<RecordedRequest> log, Supplier<String> entries) throws IOException {
        MockWebServer fake = new MockWebServer();
        fake.setDispatcher(new Dispatcher() {
            @NonNull
            @Override
            public MockResponse dispatch(@NonNull RecordedRequest request) {
                log.add(request);
                if ("GET".equals(request.getMethod()) && "/api/entries".equals(request.getPath())) {
                    String body = entries.get();
                    return body == null ? new MockResponse().setResponseCode(500)
                            : new MockResponse().addHeader("Content-Type", "application/json").setBody(body)
                                    .setHeadersDelay(entriesDelayMillis, TimeUnit.MILLISECONDS);
                }
                if ("POST".equals(request.getMethod()) && "/api/update".equals(request.getPath())) {
                    CountDownLatch answer = updateAnswer;
                    if (answer != null) {
                        try {
                            answer.await(20, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    return new MockResponse().setResponseCode(updateCode).setBody("{}")
                            .setHeadersDelay(updateDelayMillis, TimeUnit.MILLISECONDS);
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        fake.start();
        return fake;
    }

    private static SharedPreferences pendingMarks() {
        return context().getSharedPreferences(PendingMarks.PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** The fake server as PendingMarks names it. */
    private String apiServer() {
        return PendingMarks.server(server.url("/api").toString());
    }

    // --- test data

    private static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private static String str(int id, Object... args) {
        return context().getString(id, args);
    }

    private static String plural(int id, int count) {
        return context().getResources().getQuantityString(id, count, count);
    }

    /** Three due vehicles: today, in 4 days (with notes), in 9 days. */
    private static String threeVehicles() {
        return json(entry(1, "BH 07 RTX", "+40723555019", 0, null),
                entry(2, "BH 12 KLM", "+40 744 123 456", 4, "Dacia Logan, blue."),
                entry(3, "BH 99 TUR", "+40741909330", 9, null));
    }

    /** More vehicles than fit on the screen, so rows are recycled while scrolling. */
    private static String manyVehicles() {
        JSONObject[] entries = new JSONObject[MANY];
        for (int i = 0; i < MANY; i++) {
            entries[i] = entry(i + 1, plate(i + 1), phone(i + 1), 1 + i % 9, null);
        }
        return json(entries);
    }

    private static String plate(int id) {
        return String.format(Locale.ROOT, "CJ %02d ABC", id);
    }

    private static String phone(int id) {
        return String.format(Locale.ROOT, "+407000000%02d", id);
    }

    private static String json(JSONObject... entries) {
        JSONArray array = new JSONArray();
        for (JSONObject entry : entries) {
            array.put(entry);
        }
        return array.toString();
    }

    private static JSONObject entry(long id, String tag, Object phone, int daysLeft, String details) {
        LocalDate expiry = LocalDate.now().plusDays(daysLeft);
        try {
            return new JSONObject()
                    .put("id", id).put("tag", tag).put("phone", phone)
                    .put("date", expiry.minusYears(1).toString()).put("expiry", expiry.toString())
                    .put("creator", "maria").put("reminded", false).put("expired", false)
                    .put("details", details == null ? JSONObject.NULL : details);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- waiting (the list loads over HTTP in the background, which Espresso does not see)

    private static void eventually(Runnable assertion) {
        eventually(assertion, 10_000);
    }

    private static void eventually(Runnable assertion, long millis) {
        long end = SystemClock.uptimeMillis() + millis;
        while (true) {
            try {
                assertion.run();
                return;
            } catch (Throwable notYet) {
                if (SystemClock.uptimeMillis() > end) {
                    throw notYet;
                }
                SystemClock.sleep(100);
            }
        }
    }

    private static void waitForText(String text) {
        eventually(() -> onView(withText(text)).check(matches(isDisplayed())));
    }

    private RecordedRequest waitForPost(long millis) {
        long end = SystemClock.uptimeMillis() + millis;
        do {
            for (RecordedRequest request : requests) {
                if ("POST".equals(request.getMethod())) {
                    return request;
                }
            }
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < end);
        return null;
    }

    private long postCount() {
        return requests.stream().filter(request -> "POST".equals(request.getMethod())).count();
    }

    // --- actions

    private static ActivityScenario<MainActivity> openMainScreen(String waitFor) {
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        waitForText(waitFor);
        return scenario;
    }

    private void useRealSms() {
        prefs.edit().putBoolean(SettingsActivity.KEY_SMS_SERVICE, true).commit();
    }

    /**
     * The app marks vehicles only after the screen was paused and resumed (the return from the SMS
     * app), once per vehicle. Espresso-Intents answers the SMS intent at once, which can already pause
     * and resume the screen; where it did not, simulate the return.
     */
    private RecordedRequest returnFromTheSmsAppUntilTheUpdate(ActivityScenario<MainActivity> scenario, int vehicles) {
        for (int i = 0; i < vehicles + 1; i++) {
            RecordedRequest update = waitForPost(2000);
            if (update != null) {
                return update;
            }
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
        }
        return waitForPost(5000);
    }

    private static void scrollToEndAndBack(ActivityScenario<MainActivity> scenario) {
        for (int position : new int[]{MANY / 2, MANY - 1, MANY / 2, 0}) {
            scenario.onActivity(activity ->
                    ((RecyclerView) activity.findViewById(R.id.dataEntryList)).scrollToPosition(position));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        }
    }

    // --- new design

    @Test
    public void theNewDesignShowsTheVehiclesAsCards() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withId(R.id.titleCount)).check(matches(withText("3")));
            onView(withText(str(R.string.days_today))).check(matches(isDisplayed()));
            onView(withText(plural(R.plurals.days_left, 4))).check(matches(isDisplayed()));
            onView(withText("Dacia Logan, blue.")).check(matches(isDisplayed()));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 0))));
        }
    }

    @Test
    public void aFailedLoadStillShowsTheEmptyStateAndTheCounts() {
        entriesBody = null;

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            eventually(() -> onView(withId(R.id.emptyText)).check(matches(isDisplayed())));
            onView(withId(R.id.titleCount)).check(matches(withText("0")));
            onView(withId(R.id.filterAll)).check(matches(withText(str(R.string.filter_all, 0))));
            onView(withId(R.id.filterWeek)).check(matches(withText(str(R.string.filter_week, 0))));
        }
    }

    @Test
    public void callOpensThePhoneAppWithTheNumber() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.call_vehicle, "BH 12 KLM"))).perform(click());

            intended(allOf(hasAction(Intent.ACTION_DIAL), hasData(Uri.parse("tel:+40744123456"))));
        }
    }

    @Test
    public void aVehicleWithoutAPhoneNumberHasNoCallButton() {
        entriesBody = json(entry(1, "BH 01 NUL", JSONObject.NULL, 2, null),
                entry(2, "BH 02 EMP", "", 3, null),
                entry(3, "BH 03 TEL", "+40723555019", 4, null));

        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 03 TEL")) {
            onView(withContentDescription(str(R.string.call_vehicle, "BH 01 NUL"))).check(matches(withEffectiveVisibility(GONE)));
            onView(withContentDescription(str(R.string.call_vehicle, "BH 02 EMP"))).check(matches(withEffectiveVisibility(GONE)));
            onView(withContentDescription(str(R.string.call_vehicle, "BH 03 TEL"))).check(matches(withEffectiveVisibility(VISIBLE)));
        }
    }

    /** Two vehicles without a phone number (JSON null and empty) and one with a number. */
    private static String vehiclesWithoutPhones() {
        return json(entry(1, "BH 01 NUL", JSONObject.NULL, 2, null),
                entry(2, "BH 02 EMP", "", 3, null),
                entry(3, "BH 03 TEL", "+40723555019", 4, null));
    }

    @Test
    public void aVehicleWithoutAPhoneNumberCannotBeSelectedOrMarkedInTheNewDesign() {
        useRealSms();
        entriesBody = vehiclesWithoutPhones();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 03 TEL")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 01 NUL"))).check(matches(not(isEnabled())));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 02 EMP"))).check(matches(not(isEnabled())));
            onView(withText("BH 01 NUL")).perform(click()); // a tap on the card does not select it
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 0))));

            onView(withId(R.id.selectAllButton)).perform(click()); // selects only the vehicle with a number
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1)))).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request", update);
            assertEquals("only the vehicle with a number", "{\"ids\":[3]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
            intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40723555019"))));
        }
    }

    @Test
    public void aListAnswerThatArrivesAfterADesignChangeDoesNotReachTheOldScreen() {
        // Save in Settings loads the list, then onResume rebuilds the screen in the other design.
        // Android gives the window to the new screen, so the old screen's slow answer found no
        // title (the classic layout has none) and crashed the app (release e2e, 2026-11-30).
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            entriesDelayMillis = 1500;
            onView(withId(R.id.button_settings)).perform(click());
            onView(withId(R.id.designSwitch)).perform(scrollTo(), click());
            onView(withId(R.id.btnSaveSettings)).perform(click());

            // The rebuilt screen is classic and loads its own list
            waitForText("BH 12 KLM");
            SystemClock.sleep(2 * entriesDelayMillis); // every answer of the old screen has arrived
            scenario.onActivity(activity -> {
                assertNull("the classic layout has no title", activity.findViewById(R.id.titleText));
                assertEquals(Lifecycle.State.RESUMED, activity.getLifecycle().getCurrentState());
            });
            onView(withText("BH 12 KLM")).check(matches(isDisplayed()));
        }
    }

    /**
     * Vehicle 2 (BH 12 KLM) waits for its mark, so the start of the screen sends POST /update. Its
     * answer waits until the screen is rebuilt in the classic look (design switch, Save), and the
     * list answers of the rebuilt screen come only after that update has ended: the list was read
     * before the mark, so it still has vehicle 2.
     */
    private ActivityScenario<MainActivity> rebuildTheScreenWhileTheMarkUpdateRuns() {
        useRealSms();
        new PendingMarks(context()).add(apiServer(), 2);
        updateAnswer = new CountDownLatch(1);
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        eventually(() -> assertEquals("the update is on its way", 1, postCount()));
        entriesDelayMillis = 5000;
        onView(withId(R.id.button_settings)).perform(click());
        onView(withId(R.id.designSwitch)).perform(scrollTo(), click());
        onView(withId(R.id.btnSaveSettings)).perform(click());
        eventually(() -> scenario.onActivity(activity ->
                assertNull("rebuilt in the classic look", activity.findViewById(R.id.titleText))));
        updateAnswer.countDown(); // the update ends on the old, destroyed screen
        return scenario;
    }

    @Test
    public void anUpdateThatEndsAfterADesignChangeSavesTheMarkAndTheRebuiltScreenStillHidesTheVehicle() {
        try (ActivityScenario<MainActivity> scenario = rebuildTheScreenWhileTheMarkUpdateRuns()) {
            eventually(() -> assertTrue("the old screen saved the mark as done",
                    new PendingMarks(context()).ids(apiServer()).isEmpty()));
            // A list load of the old screen would take the newest place, and the rebuilt screen would stay empty
            waitForText("BH 07 RTX");
            // Its list was read before the mark: the update of the old screen must still hide vehicle 2 here
            onView(withText("BH 12 KLM")).check(doesNotExist());
            assertEquals("no second update", 1, postCount());
            scenario.onActivity(activity -> assertEquals(Lifecycle.State.RESUMED, activity.getLifecycle().getCurrentState()));
        }
    }

    @Test
    public void aFailedUpdateThatEndsAfterADesignChangeStillSaysSoAndKeepsTheMark() {
        updateCode = 500;
        recordToasts();
        try (ActivityScenario<MainActivity> ignored = rebuildTheScreenWhileTheMarkUpdateRuns()) {
            assertAToastShows(str(R.string.update_failed));
            assertTrue("the mark still waits", new PendingMarks(context()).ids(apiServer()).contains(2L));
            waitForText("BH 07 RTX");
            onView(withText("BH 12 KLM")).check(doesNotExist()); // handed to the SMS app: never offered again
        }
    }

    @Test
    public void aVehicleWithoutAPhoneNumberCannotBeSelectedOrMarkedInTheClassicLook() {
        useRealSms();
        prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, false).commit();
        entriesBody = vehiclesWithoutPhones();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 03 TEL")) {
            onView(withText("BH 01 NUL")).perform(click()); // a tap on the row does not select it
            onView(withId(R.id.selectAllButton)).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withText(plural(R.plurals.send_dialog_message, 1))).check(matches(isDisplayed()));
            onView(withText(str(R.string.yes))).perform(click());

            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request", update);
            assertEquals("only the vehicle with a number", "{\"ids\":[3]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
        }
    }

    @Test
    public void selectAllWithOnlyVehiclesWithoutAPhoneNumberSelectsNothing() {
        entriesBody = json(entry(1, "BH 01 NUL", JSONObject.NULL, 2, null), entry(2, "BH 02 EMP", "", 3, null));

        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 02 EMP")) {
            onView(withId(R.id.selectAllButton)).perform(click());

            onView(withId(R.id.selectAllButton)).check(matches(withText(str(R.string.select_all))));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 0))));
        }
    }

    @Test
    public void aVehicleWithoutAPhoneNumberShowsNoEmptyPhoneLine() {
        entriesBody = vehiclesWithoutPhones();

        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 03 TEL")) {
            for (String plate : new String[]{"BH 01 NUL", "BH 02 EMP"}) {
                onView(allOf(withId(R.id.phoneText), isDescendantOfA(allOf(withId(R.id.card), hasDescendant(withText(plate))))))
                        .check(matches(withEffectiveVisibility(GONE)));
            }
            onView(withText("+40723555019")).check(matches(isDisplayed()));
        }

        prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, false).commit();
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 03 TEL")) {
            for (String plate : new String[]{"BH 01 NUL", "BH 02 EMP"}) {
                onView(allOf(withId(R.id.phoneText), withParent(hasDescendant(withText(plate)))))
                        .check(matches(withEffectiveVisibility(GONE)));
            }
            onView(withText(str(R.string.entry_phone, "+40723555019"))).check(matches(isDisplayed()));
        }
    }

    @Test
    public void theTodayFilterHidesLaterVehiclesAndClearsTheirSelection() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 1))));

            onView(withId(R.id.filterToday)).perform(click());

            onView(withText("BH 07 RTX")).check(matches(isDisplayed()));
            onView(withText("BH 12 KLM")).check(doesNotExist());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 0))));
        }
    }

    @Test
    public void theAppAsksForNoSmsPermission() throws PackageManager.NameNotFoundException {
        // It never sends an SMS itself: it opens the SMS app (ACTION_SENDTO), which needs no permission.
        // An SMS permission only made Play Protect warn about each new build.
        String[] requested = context().getPackageManager()
                .getPackageInfo(context().getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
        List<String> permissions = requested == null ? Collections.<String>emptyList() : Arrays.asList(requested);
        for (String sms : new String[]{Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS,
                Manifest.permission.RECEIVE_SMS}) {
            assertFalse(sms, permissions.contains(sms));
        }
    }

    @Test
    public void aTestSendOpensNoSmsAppAndTellsTheServerNothing() {
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withText(str(R.string.sheet_info_test))).check(matches(isDisplayed()));

            onView(withId(R.id.sheetConfirm)).perform(click());
            SystemClock.sleep(2500); // the test send handles one vehicle per second

            intended(hasAction(Intent.ACTION_SENDTO), times(0));
            assertEquals("no update request", 0, postCount());
        }
    }

    @Test
    public void aRealSendOpensTheSmsAppAndMarksTheVehicleAfterTheReturn() {
        useRealSms();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1)))).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40 744 123 456")),
                    hasExtra(equalTo("sms_body"), containsString("BH 12 KLM"))));

            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request after the return", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
            assertNull("a normal end leaves no stopped send", new PendingMarks(context()).takeStoppedSend());
        }
    }

    @Test
    public void aSecondSendCannotStartWhileASendRuns() {
        useRealSms();
        // The stub of the SMS intent can pause and resume the screen at once; on a slow device the
        // send could end before the checks below. The longer wait keeps it running meanwhile.
        MainActivity.returnDelayMillis = 3000;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            // While the send runs, the button is disabled and a click does not open a second send
            scenario.onActivity(activity -> {
                Button send = activity.findViewById(R.id.sendAllButton);
                assertFalse("send button disabled during a send", send.isEnabled());
                ColorStateList background = send.getBackgroundTintList();
                assertEquals("send button shows the disabled colour",
                        background.getColorForState(new int[]{-android.R.attr.state_enabled}, 0),
                        background.getColorForState(send.getDrawableState(), 0));
                send.performClick();
            });
            onView(withId(R.id.sheetConfirm)).check(doesNotExist());

            MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 2);
            assertNotNull("update request after the returns", update);
            assertEquals("both vehicles of the one send", "{\"ids\":[2,3]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
            intended(hasAction(Intent.ACTION_SENDTO), times(2));
            eventually(() -> onView(withId(R.id.sendAllButton)).check((view, noView) ->
                    assertTrue("send button enabled again", view.isEnabled())));
        }
    }

    @Test
    public void theDisabledSendButtonLooksDifferentInBothDesignsAndThemes() {
        int[] enabled = {android.R.attr.state_enabled};
        int[] disabled = {-android.R.attr.state_enabled};
        try {
            for (int nightMode : new int[]{AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES}) {
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(nightMode));
                for (boolean newDesign : new boolean[]{true, false}) {
                    prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, newDesign).commit();
                    String look = (newDesign ? "new design" : "classic look") + ", night mode " + nightMode;

                    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                        scenario.onActivity(activity -> {
                            Button send = activity.findViewById(R.id.sendAllButton);
                            ColorStateList background = send.getBackgroundTintList();
                            ColorStateList text = send.getTextColors();
                            assertNotNull(look + ": background tint", background);
                            assertNotEquals(look + ": background", background.getColorForState(enabled, 0),
                                    background.getColorForState(disabled, 0));
                            assertNotEquals(look + ": text", text.getColorForState(enabled, 0),
                                    text.getColorForState(disabled, 0));
                        });
                    }
                }
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        }
    }

    @Test
    public void leavingTheScreenRightAfterTheReturnFromTheSmsAppDoesNotStallTheSend() {
        useRealSms();
        // A longer wait before the next SMS app, so the test surely leaves the screen during it
        long delay = 3000;
        MainActivity.returnDelayMillis = delay;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));

            // Back from the first SMS app, then Home before the next SMS app opens
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.moveToState(Lifecycle.State.CREATED);
            SystemClock.sleep(delay + 1000);
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // no SMS app from the hidden screen
            assertEquals("no update request yet", 0, postCount());

            // Back on the screen: the send goes on with the second vehicle
            scenario.moveToState(Lifecycle.State.RESUMED);
            eventually(() -> intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40741909330")))));

            MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request after the last vehicle", update);
            assertEquals("both vehicles of the send", "{\"ids\":[2,3]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
            intended(hasAction(Intent.ACTION_SENDTO), times(2));
            eventually(() -> onView(withId(R.id.sendAllButton)).check((view, noView) ->
                    assertTrue("send button enabled again", view.isEnabled())));
        }
    }

    @Test
    public void openingSettingsRightAfterTheReturnAndSwitchingToTestModeKeepsTheRealSend() {
        useRealSms();
        MainActivity.returnDelayMillis = 3000; // time to open Settings before the next SMS app opens

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            // Back from the first SMS app, then at once the gear: Settings opens before the next SMS app
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withId(R.id.button_settings)).perform(click());
            eventually(() -> onView(withId(R.id.btnSaveSettings)).check(matches(isDisplayed())));
            SystemClock.sleep(3500);
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // no SMS app on top of Settings

            // Test mode for the next send, saved; back on the main screen the running send stays real
            onView(withId(R.id.toggle_sms_service)).perform(scrollTo(), click());
            onView(withId(R.id.btnSaveSettings)).perform(click());
            waitForText("BH 07 RTX");
            onView(withId(R.id.sendAllButton)).check(matches(anyOf(withText(str(R.string.send_sms_count, 0)),
                    withText(str(R.string.send_sms_count, 1)), withText(str(R.string.send_sms_count, 2)))));
            eventually(() -> intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40741909330")))));

            MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request after the last vehicle", update);
            assertEquals("both vehicles of the real send", "{\"ids\":[2,3]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
            // After the send, the button shows the new mode
            eventually(() -> onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 0)))));
        }
    }

    @Test
    public void aRecreateWhileTheSmsAppIsOpenKeepsTheSendAndMarksEveryVehicleOnce() {
        useRealSms();
        // The stub of the SMS intent can pause and resume the screen at once; the longer wait keeps
        // the second SMS app until after the recreate
        MainActivity.returnDelayMillis = 3000;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));

            // The SMS app is open, the phone turns (Android recreates the screen), the user comes back
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.recreate();
            scenario.moveToState(Lifecycle.State.RESUMED);

            // The new screen shows the vehicle that the send still handles as checked
            eventually(() -> onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(isChecked())));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1))));

            // The send goes on with the second vehicle; the first one is not offered again meanwhile
            eventually(() -> intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40741909330")))));
            onView(withText("BH 12 KLM")).check(doesNotExist());
            MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
            RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
            assertNotNull("update request after the last vehicle", update);
            assertEquals("both vehicles of the send", "{\"ids\":[2,3]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("exactly one update request", 1, postCount());
            intended(hasAction(Intent.ACTION_SENDTO), times(2));
            eventually(() -> onView(withId(R.id.sendAllButton)).check((view, noView) ->
                    assertTrue("send button enabled again", view.isEnabled())));
            assertTrue("no mark waits any more", new PendingMarks(context()).ids(apiServer()).isEmpty());
        }
    }

    @Test
    public void aRecreateDuringATestSendKeepsTheSendRunning() {
        // Six vehicles: the test send handles one per second, so it runs through the recreate
        JSONObject[] six = new JSONObject[6];
        for (int i = 0; i < six.length; i++) {
            six[i] = entry(i + 1, plate(i + 1), phone(i + 1), 2, null);
        }
        entriesBody = json(six);

        try (ActivityScenario<MainActivity> scenario = openMainScreen(plate(1))) {
            onView(withId(R.id.selectAllButton)).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            // The phone turns: Android recreates the screen
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.recreate();
            scenario.moveToState(Lifecycle.State.RESUMED);

            // The new screen goes on with the same send: Send stays disabled until it ends
            scenario.onActivity(activity -> assertFalse("the send still runs",
                    activity.findViewById(R.id.sendAllButton).isEnabled()));
            eventually(() -> onView(withId(R.id.sendAllButton)).check((view, noView) ->
                    assertTrue("the send ended", view.isEnabled())));
            intended(hasAction(Intent.ACTION_SENDTO), times(0)); // test mode opens no SMS app
            assertEquals("test mode tells the server nothing", 0, postCount());
        }
    }

    /** Starts a real send to BH 12 KLM (id 2) and BH 99 TUR (id 3); the first SMS app opened. */
    private void startARealSendToTwoVehicles() {
        onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
        onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
        onView(withId(R.id.sendAllButton)).perform(click());
        onView(withId(R.id.sheetConfirm)).perform(click());
        intended(hasAction(Intent.ACTION_SENDTO), times(1));
    }

    /** Away and back with the normal wait: the send goes on with the next vehicle. */
    private static void goOnWithTheSend(ActivityScenario<MainActivity> scenario) {
        MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
        scenario.moveToState(Lifecycle.State.STARTED);
        scenario.moveToState(Lifecycle.State.RESUMED);
    }

    @Test
    public void aVehicleUncheckedBeforeAReloadStaysOutOfTheSend() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000; // no next SMS app on its own during the reloads

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles();
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click()); // out

            // A pull to refresh and a recreate load the list again: the vehicle stays unchecked
            onView(withId(R.id.dataEntryList)).perform(swipeDown());
            SystemClock.sleep(1000);
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(not(isChecked())));
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.recreate();
            scenario.moveToState(Lifecycle.State.RESUMED);
            eventually(() -> onView(withText("BH 99 TUR")).check(matches(isDisplayed())));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(not(isChecked())));

            goOnWithTheSend(scenario);
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("only the vehicle that got its SMS", "{\"ids\":[2]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
        }
    }

    @Test
    public void aFilterSetWithoutAListTakesOutTheHiddenVehiclesWhenTheListLoads() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles(); // BH 12 KLM (in 4 days) got its SMS; BH 99 TUR (in 9 days) waits

            // Recreated while the server does not answer: the new screen has no list
            entriesBody = null;
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.recreate();
            scenario.moveToState(Lifecycle.State.RESUMED);
            eventually(() -> onView(withId(R.id.emptyText)).check(matches(isDisplayed())));

            // "This week" while there is no list; then the list of the send's server loads
            onView(withId(R.id.filterWeek)).perform(click());
            entriesBody = threeVehicles();
            onView(withId(R.id.swipeRefreshLayout)).perform(swipeDown());
            eventually(() -> onView(withText("BH 07 RTX")).check(matches(isDisplayed())));
            onView(withText("BH 99 TUR")).check(doesNotExist()); // hidden by the filter

            goOnWithTheSend(scenario);
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("the hidden vehicle got no SMS", "{\"ids\":[2]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
        }
    }

    @Test
    public void aVehicleWhosePhoneNumberChangesDuringASendGetsNoSmsToTheOldNumber() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000;
        recordToasts();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles(); // BH 12 KLM got its SMS; BH 99 TUR (+40741909330) waits

            // On the server the phone number of BH 99 TUR changes; the list loads again
            entriesBody = json(entry(1, "BH 07 RTX", "+40723555019", 0, null),
                    entry(2, "BH 12 KLM", "+40 744 123 456", 4, "Dacia Logan, blue."),
                    entry(3, "BH 99 TUR", "+40741000999", 9, null));
            onView(withId(R.id.swipeRefreshLayout)).perform(swipeDown());
            eventually(() -> onView(withText("+40741000999")).check(matches(isDisplayed())));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(not(isChecked())));

            goOnWithTheSend(scenario);
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("only the vehicle that got its SMS", "{\"ids\":[2]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // no SMS to the old or the new number
            assertTheSendResultShows(context().getResources().getQuantityString(R.plurals.send_skipped, 1, 1));
        }
    }

    @Test
    public void theEndOfASendSaysHowManyVehiclesAShorterListSkipped() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000;
        recordToasts();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles(); // BH 12 KLM got its SMS; BH 99 TUR waits

            // The list loads again without BH 99 TUR (for example reminded on the web meanwhile)
            entriesBody = json(entry(1, "BH 07 RTX", "+40723555019", 0, null));
            onView(withId(R.id.swipeRefreshLayout)).perform(swipeDown());
            eventually(() -> onView(withText("BH 99 TUR")).check(doesNotExist()));

            goOnWithTheSend(scenario);
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            assertTheSendResultShows(context().getString(R.string.all_sms_handled) + " "
                    + context().getResources().getQuantityString(R.plurals.send_skipped, 1, 1));
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
        }
    }

    @Test
    public void aServerChangeDuringASendKeepsTheSendsOwnVehiclesAndServer() throws IOException {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000;
        // Server B has its own vehicle 3: another customer
        List<RecordedRequest> otherRequests = new CopyOnWriteArrayList<>();
        MockWebServer other = fakeServer(otherRequests,
                () -> json(entry(3, "CJ 33 OTH", "+40700000333", 2, null), entry(4, "CJ 44 OTH", "+40700000444", 3, null)));

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles(); // server A: vehicles 2 and 3

            // In the delay the user switches to server B in Settings; its list loads
            scenario.moveToState(Lifecycle.State.CREATED);
            prefs.edit().putString(SettingsActivity.KEY_API_URL, other.url("/api").toString()).commit();
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withId(R.id.dataEntryList)).perform(swipeDown());
            eventually(() -> onView(withText("CJ 33 OTH")).check(matches(isDisplayed())));
            onView(withContentDescription(str(R.string.select_vehicle, "CJ 33 OTH"))).check(matches(not(isChecked())));

            // The send goes on with its own vehicle 3 of server A
            goOnWithTheSend(scenario);
            eventually(() -> intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:+40741909330")),
                    hasExtra(equalTo("sms_body"), containsString("BH 99 TUR")))));
            intended(hasAction(Intent.ACTION_SENDTO), times(2));
            onView(withText("CJ 33 OTH")).check(matches(isDisplayed())); // B's vehicle 3 stays on screen

            goOnWithTheSend(scenario); // back from the second SMS app: the end of the send
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the marks go to server A", update);
            assertEquals("{\"ids\":[2,3]}", update.getBody().readUtf8());
            SystemClock.sleep(1000);
            assertEquals("no update request to server B",
                    0, otherRequests.stream().filter(request -> "POST".equals(request.getMethod())).count());
        } finally {
            other.shutdown();
        }
    }

    @Test
    public void theUpdateOfASendUsesTheKeyAndHeaderOfItsStart() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            startARealSendToTwoVehicles();
            // During the send Settings gets another header name and key (for another server)
            prefs.edit().putString(SettingsActivity.KEY_API_HEADER, "X-OTHER-KEY")
                    .putString(SettingsActivity.KEY_API_KEY, "other-key").commit();

            goOnWithTheSend(scenario); // the second vehicle
            eventually(() -> intended(hasAction(Intent.ACTION_SENDTO), times(2)));
            goOnWithTheSend(scenario); // the end of the send
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("secret-key", update.getHeader("X-API-KEY"));
            assertNull(update.getHeader("X-OTHER-KEY"));
        }
    }

    @Test
    public void aVehicleUncheckedAfterARecreateIsNotSent() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000; // no next SMS app on its own while the test unchecks

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.recreate();
            scenario.moveToState(Lifecycle.State.RESUMED);

            // On the new screen the user takes the second vehicle out of the send
            eventually(() -> onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(isChecked())));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());

            // Away and back again with the normal wait: the send goes on and skips the unchecked vehicle
            MainActivity.returnDelayMillis = MainActivity.RETURN_DELAY_MILLIS;
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("update request at the end of the send", update);
            assertEquals("only the vehicle that got its SMS", "{\"ids\":[2]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
        }
    }

    @Test
    public void aSendStoppedByAndroidIsReportedOnceAtTheNextStart() {
        useRealSms();
        // Android stopped the app after the first of three vehicles; the mark of that vehicle waits
        PendingMarks marks = new PendingMarks(context());
        marks.add(apiServer(), 2);
        marks.sendProgress(1, 3);
        recordToasts();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            assertAToastShows(context().getResources().getQuantityString(R.plurals.send_stopped, 3, 1, 3));
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the waiting mark goes out", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(0)); // the other vehicles get no SMS on their own
            assertNull("the message shows once", marks.takeStoppedSend());
        }
    }

    /** From now on the texts of the toasts are recorded (from their accessibility events). */
    private void recordToasts() {
        InstrumentationRegistry.getInstrumentation().getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                toasts.add(String.valueOf(event.getText())); // a toast
            }
        });
    }

    /**
     * The result bar at the end of a send shows this text, and its last line is whole: a toast cut the
     * number of vehicles that a reload took out ("1 ve...").
     */
    private static void assertTheSendResultShows(String text) {
        eventually(() -> onView(withId(com.google.android.material.R.id.snackbar_text))
                .check(matches(allOf(isDisplayed(), withText(containsString(text)))))
                .check((view, noView) -> {
                    Layout layout = ((TextView) view).getLayout();
                    assertNotNull("laid out", layout);
                    assertEquals("nothing cut with an ellipsis", 0, layout.getEllipsisCount(layout.getLineCount() - 1));
                }), 15_000);
    }

    @Test
    public void theSendResultClosesWithOkAndStaysAfterATurnOfThePhone() {
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            String result = str(R.string.test_mode_nothing_sent);
            assertTheSendResultShows(result);

            scenario.recreate(); // a turn of the phone while the result shows
            assertTheSendResultShows(result);

            onView(withId(com.google.android.material.R.id.snackbar_action)).perform(click());
            eventually(() -> onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist()));
            scenario.recreate();
            SystemClock.sleep(500);
            onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist()); // read: not again
        }
    }

    @Test
    public void aTurnOfThePhoneRightAfterOkDoesNotShowTheResultAgain() {
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            assertTheSendResultShows(str(R.string.test_mode_nothing_sent));

            scenario.onActivity(activity -> {
                activity.findViewById(com.google.android.material.R.id.snackbar_action).performClick();
                activity.recreate(); // a turn of the phone before the exit animation of the bar ends
            });

            waitForText("BH 12 KLM");
            SystemClock.sleep(500);
            onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist());
        }
    }

    @Test
    public void aNewSendHidesTheResultOfTheLastOne() {
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            assertTheSendResultShows(str(R.string.test_mode_nothing_sent)); // for 6 s; test mode keeps the check

            // The next send, a real one that waits for the return from the SMS app: the result of the
            // last send goes at once, and it does not come back after a turn of the phone
            useRealSms();
            MainActivity.returnDelayMillis = 60_000; // the send waits for goOnWithTheSend
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
            onView(withId(R.id.sendAllButton)).check(matches(not(isEnabled()))); // the send runs
            eventually(() -> onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist()), 2000);
            scenario.recreate();
            onView(withId(R.id.sendAllButton)).check(matches(not(isEnabled()))); // still the same send
            onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist());

            goOnWithTheSend(scenario);
            assertTheSendResultShows(str(R.string.all_sms_handled)); // the result of the new send
        }
    }

    @Test
    public void aTurnOfThePhoneBeforeTheEndOfSendUpdateKeepsNoCheck() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000; // the next step waits for goOnWithTheSend
        updateAnswer = new CountDownLatch(1); // the end-of-send update waits for the server

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
            // During the send the user checks a vehicle that is not part of it
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).perform(click());

            goOnWithTheSend(scenario); // the send ends; its update waits
            eventually(() -> assertEquals("the end-of-send update", 1, postCount()));
            scenario.recreate(); // a turn of the phone before the update answers

            waitForText("BH 07 RTX");
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).check(matches(not(isChecked())));
            updateAnswer.countDown();
        }
    }

    @Test
    public void aSendThatEndsBeforeTheFirstListAfterATurnOfThePhoneKeepsNoOldCheck() {
        useRealSms();
        MainActivity.returnDelayMillis = 60_000; // the next step waits for goOnWithTheSend
        updateAnswer = new CountDownLatch(1); // the end-of-send update waits for the server: no reload

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            intended(hasAction(Intent.ACTION_SENDTO), times(1));
            // During the send the user checks a vehicle that is not part of it
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).perform(click());

            // A turn of the phone: the rebuilt screen keeps that check for its first list, which is slow
            entriesDelayMillis = 3000;
            scenario.recreate();
            goOnWithTheSend(scenario); // the send ends before that list arrives; its update waits

            waitForText("BH 07 RTX");
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).check(matches(not(isChecked())));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 0))));
            updateAnswer.countDown();
        }
    }

    @Test
    public void aTurnOfThePhoneOutsideASendKeepsTheCheckedVehicles() {
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 1))));

            scenario.recreate();

            waitForText("BH 12 KLM");
            eventually(() -> onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM")))
                    .check(matches(isChecked())));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).check(matches(not(isChecked())));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send_count, 1))));
        }
    }

    /** A recorded toast contains this text. Toasts of earlier tests can still wait in the queue (3.5 s each). */
    private void assertAToastShows(String text) {
        eventually(() -> assertTrue("\"" + text + "\" in " + toasts,
                toasts.stream().anyMatch(toast -> toast.contains(text))), 30_000);
    }

    @Test
    public void marksOfAnEarlierBuildAreMovedAndSentToTheServerInSettings() {
        useRealSms();
        // An earlier build of release 1.2 saved all waiting ids under one key
        pendingMarks().edit().putString("ids", "2").commit();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the old mark goes to the server in Settings", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            eventually(() -> assertTrue("no mark waits any more", new PendingMarks(context()).ids(apiServer()).isEmpty()));
            assertFalse("the old key is gone", pendingMarks().contains("ids"));
        }
    }

    @Test
    public void marksLeftByAStoppedAppAreSentAtTheNextStartWithoutAnSms() {
        useRealSms();
        // An earlier run handed vehicles 2 and 3 to the SMS app, and then Android stopped the app
        PendingMarks marks = new PendingMarks(context());
        marks.add(apiServer(), 2);
        marks.add(apiServer(), 3);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the marks go to the server at the start", update);
            assertEquals("{\"ids\":[2,3]}", update.getBody().readUtf8());
            waitForText("BH 12 KLM");
            intended(hasAction(Intent.ACTION_SENDTO), times(0)); // no SMS again
            assertEquals("exactly one update request", 1, postCount());
            assertTrue("no mark waits any more", marks.ids(apiServer()).isEmpty());
        }
    }

    @Test
    public void aFailedUpdateKeepsTheMarksAndTheNextStartSendsThem() {
        useRealSms();
        updateCode = 500;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            assertNotNull("update request", returnFromTheSmsAppUntilTheUpdate(scenario, 1));

            // The server did not mark it: the mark waits, and the vehicle is not offered for a second SMS
            eventually(() -> assertEquals(Collections.singleton(2L), new PendingMarks(context()).ids(apiServer())));
            SystemClock.sleep(1000); // the list loads again after the failed update
            onView(withText("BH 07 RTX")).check(matches(isDisplayed()));
            onView(withText("BH 12 KLM")).check(doesNotExist());
        }

        updateCode = 200;
        requests.clear();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the next start sends the waiting mark", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            waitForText("BH 12 KLM"); // the fake server still lists it
            assertTrue("no mark waits any more", new PendingMarks(context()).ids(apiServer()).isEmpty());
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // only the SMS of the first run
        }
    }

    @Test
    public void testModeSendsNoWaitingMarkAndKeepsTheVehicleHidden() {
        // Vehicle 2 got its SMS in a real send; then the user switched to test mode
        new PendingMarks(context()).add(apiServer(), 2);

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 07 RTX")) {
            scenario.moveToState(Lifecycle.State.STARTED); // also no retry when the screen comes back
            scenario.moveToState(Lifecycle.State.RESUMED);
            SystemClock.sleep(1500);
            assertEquals("test mode sends nothing to the server", 0, postCount());
            onView(withText("BH 12 KLM")).check(doesNotExist()); // it already got its SMS
            assertEquals(Collections.singleton(2L), new PendingMarks(context()).ids(apiServer()));
        }

        useRealSms();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("real mode sends the waiting mark", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
        }
    }

    @Test
    public void aFailedUpdateIsRetriedWhenTheScreenComesBackAndOnPullToRefresh() {
        useRealSms();
        updateCode = 500;

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            assertNotNull("update request", returnFromTheSmsAppUntilTheUpdate(scenario, 1));
            waitForText("BH 07 RTX"); // the list loaded again after the failed update
            SystemClock.sleep(1000);
            assertEquals(1, postCount());

            // Back on the screen: one more try (it fails again)
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            eventually(() -> assertEquals("a retry when the screen comes back", 2, postCount()));
            SystemClock.sleep(1000); // its answer and the new list
            assertEquals(Collections.singleton(2L), new PendingMarks(context()).ids(apiServer()));

            // The server works again: a pull to refresh sends the mark
            updateCode = 200;
            onView(withId(R.id.dataEntryList)).perform(swipeDown());
            eventually(() -> assertEquals("a retry on pull to refresh", 3, postCount()));
            eventually(() -> assertTrue("no mark waits any more", new PendingMarks(context()).ids(apiServer()).isEmpty()));
            assertEquals("{\"ids\":[2]}", requests.stream().filter(request -> "POST".equals(request.getMethod()))
                    .reduce((first, second) -> second).get().getBody().readUtf8());
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // no SMS again
        }
    }

    /** No mark waits for any server. */
    private static void assertNoMarkWaits() {
        for (String key : pendingMarks().getAll().keySet()) {
            assertFalse("no waiting mark: " + key, key.startsWith("ids"));
        }
    }

    /**
     * The user selected vehicles of server A, then saved a broken server address in Settings. A tap on
     * Send sends nothing; the list loads again, fails, and the stale list of A goes.
     */
    private void assertAStaleListIsNeverSent(String brokenUrl) {
        useRealSms();
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            prefs.edit().putString(SettingsActivity.KEY_API_URL, brokenUrl).commit();

            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).check(doesNotExist());
            eventually(() -> onView(withId(R.id.emptyText)).check(matches(isDisplayed())));
            onView(withText("BH 12 KLM")).check(doesNotExist());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 0))));

            onView(withId(R.id.sendAllButton)).perform(click()); // one more tap: nothing to send
            onView(withId(R.id.sheetConfirm)).check(doesNotExist());
            SystemClock.sleep(1000);
            intended(hasAction(Intent.ACTION_SENDTO), times(0));
            assertEquals("no update request", 0, postCount());
            assertNoMarkWaits();
        }
    }

    @Test
    public void aStaleListIsNeverSentAfterAChangeToAnUnreachableServer() {
        assertAStaleListIsNeverSent("http://127.0.0.1:9/api");
    }

    @Test
    public void aStaleListIsNeverSentAfterAChangeToAnUnreadableAddress() {
        assertAStaleListIsNeverSent("not a url");
    }

    @Test
    public void sendWithoutAListAsksToLoadTheListFirst() {
        useRealSms();
        entriesBody = null; // the first load fails: no list
        recordToasts();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            eventually(() -> onView(withId(R.id.emptyText)).check(matches(isDisplayed())));
            entriesBody = threeVehicles(); // the server works again

            onView(withId(R.id.sendAllButton)).perform(click());
            assertAToastShows(str(R.string.load_list_first));
            assertFalse("not the message for changed settings",
                    toasts.stream().anyMatch(toast -> toast.contains(str(R.string.settings_changed_reload))));
            waitForText("BH 12 KLM"); // the list loaded again
            onView(withId(R.id.sheetConfirm)).check(doesNotExist());
            intended(hasAction(Intent.ACTION_SENDTO), times(0));
        }
    }

    @Test
    public void aFailedLoadForAnotherServerClearsTheListAndItsSelection() {
        useRealSms();
        try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            prefs.edit().putString(SettingsActivity.KEY_API_URL, "http://127.0.0.1:9/api").commit();

            onView(withId(R.id.dataEntryList)).perform(swipeDown()); // the load for the new server fails
            eventually(() -> onView(withId(R.id.emptyText)).check(matches(isDisplayed())));
            onView(withText("BH 12 KLM")).check(doesNotExist());
            onView(withId(R.id.titleCount)).check(matches(withText("0")));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 0))));
        }
    }

    private long listRequests() {
        return requests.stream().filter(request -> "GET".equals(request.getMethod())).count();
    }

    @Test
    public void aSlowListAnswerFromBeforeTheUpdateDoesNotBringTheVehicleBack() {
        useRealSms();
        updateDelayMillis = 4000; // the update at the end of the send takes a while

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());
            assertNotNull("the update starts", returnFromTheSmsAppUntilTheUpdate(scenario, 1));

            // While it runs, a pull to refresh: the server reads the list before the update (vehicle 2
            // still due) and answers late
            entriesDelayMillis = 6000;
            long before = listRequests();
            onView(withId(R.id.swipeRefreshLayout)).perform(swipeDown());
            eventually(() -> assertEquals(before + 1, listRequests()));
            // The reload after the successful update fails
            entriesDelayMillis = 0;
            entriesBody = null;

            SystemClock.sleep(8000); // the update, the failed reload, then the late old answer
            onView(withText("BH 12 KLM")).check(doesNotExist()); // not offered for a second SMS
            onView(withText("BH 07 RTX")).check(matches(isDisplayed())); // the list stays
            assertTrue("the mark is done", new PendingMarks(context()).ids(apiServer()).isEmpty());
        }
    }

    @Test
    public void aReloadThatIsNotTheEndOfASendKeepsTheSelection() {
        useRealSms();
        // A mark of an earlier send waits and the server still fails: every return retries and reloads
        updateCode = 500;
        new PendingMarks(context()).add(apiServer(), 9);

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            eventually(() -> assertEquals(1, postCount()));
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).perform(click());

            // Back on the screen: the retry fails and loads the list again; the selection stays
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.moveToState(Lifecycle.State.RESUMED);
            eventually(() -> assertEquals("the retry", 2, postCount()));
            SystemClock.sleep(1500); // its answer and the new list
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).check(matches(isChecked()));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1))));

            // A pull to refresh keeps it too
            onView(withId(R.id.dataEntryList)).perform(swipeDown());
            eventually(() -> assertEquals("the retry of the pull to refresh", 3, postCount()));
            SystemClock.sleep(1500);
            onView(withContentDescription(str(R.string.select_vehicle, "BH 07 RTX"))).check(matches(isChecked()));
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1))));
        }
    }

    @Test
    public void marksForAnotherServerWaitAndAreNotHiddenThenGoOutOnTheirServer() throws IOException {
        useRealSms();
        // Vehicle 2 of server A got its SMS, but A did not mark it yet
        new PendingMarks(context()).add(apiServer(), 2);
        List<RecordedRequest> otherRequests = new CopyOnWriteArrayList<>();
        MockWebServer other = fakeServer(otherRequests, () -> entriesBody); // server B, with its own vehicle 2
        try {
            prefs.edit().putString(SettingsActivity.KEY_API_URL, other.url("/api").toString()).commit();
            try (ActivityScenario<MainActivity> ignored = openMainScreen("BH 12 KLM")) {
                SystemClock.sleep(1500);
                assertEquals("no update request to server A", 0, postCount());
                assertEquals("no update request to server B",
                        0, otherRequests.stream().filter(request -> "POST".equals(request.getMethod())).count());
                assertEquals("the mark waits for server A", Collections.singleton(2L),
                        new PendingMarks(context()).ids(apiServer()));
            }
        } finally {
            other.shutdown();
        }

        // Back on server A: the mark goes out there
        prefs.edit().putString(SettingsActivity.KEY_API_URL, server.url("/api").toString()).commit();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            RecordedRequest update = waitForPost(10_000);
            assertNotNull("the mark goes to server A", update);
            assertEquals("{\"ids\":[2]}", update.getBody().readUtf8());
            eventually(() -> assertTrue("no mark waits any more", new PendingMarks(context()).ids(apiServer()).isEmpty()));
        }
    }

    @Test
    public void withoutAnSmsAppTheSendStopsCleanlyAndMarksNothing() {
        useRealSms();
        // As on a phone without an SMS app: no app handles this scheme, so startActivity fails. The
        // stub of the SMS intent would hide that, so record the intents without stubs.
        MainActivity.smsUriScheme = "itp-no-sms-app";
        Intents.release();
        Intents.init();

        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            onView(withContentDescription(str(R.string.select_vehicle, "BH 12 KLM"))).perform(click());
            onView(withContentDescription(str(R.string.select_vehicle, "BH 99 TUR"))).perform(click());
            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click()); // the app must not crash

            eventually(() -> onView(withId(R.id.sendAllButton)).check((view, noView) ->
                    assertTrue("send button enabled again: the send ended", view.isEnabled())));
            intended(hasAction(Intent.ACTION_SENDTO), times(1)); // no try for the second vehicle
            onView(withText("BH 12 KLM")).check(matches(isDisplayed())); // not marked as reminded
            SystemClock.sleep(1000);
            assertEquals("no update request: no vehicle was handed to an SMS app", 0, postCount());
            assertEquals(Lifecycle.State.RESUMED, scenario.getState());
        }
    }

    @Test
    public void scrollingKeepsTheSelectionInTheNewDesign() {
        useRealSms();
        entriesBody = manyVehicles();

        try (ActivityScenario<MainActivity> scenario = openMainScreen(plate(1))) {
            onView(withContentDescription(str(R.string.select_vehicle, plate(1)))).perform(click());
            scrollToEndAndBack(scenario);

            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.send_sms_count, 1)))).perform(click());
            onView(withId(R.id.sheetConfirm)).perform(click());

            assertOnlyTheFirstVehicleGetsTheSms(scenario);
        }
    }

    // --- classic look

    @Test
    public void scrollingKeepsTheSelectionInTheClassicLook() {
        useRealSms();
        prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, false).commit();
        entriesBody = manyVehicles();

        try (ActivityScenario<MainActivity> scenario = openMainScreen(plate(1))) {
            onView(withText(plate(1))).perform(click()); // a tap on the row toggles its checkbox
            scrollToEndAndBack(scenario);

            onView(withId(R.id.sendAllButton)).perform(click());
            onView(withText(str(R.string.yes))).perform(click());

            assertOnlyTheFirstVehicleGetsTheSms(scenario);
        }
    }

    private void assertOnlyTheFirstVehicleGetsTheSms(ActivityScenario<MainActivity> scenario) {
        RecordedRequest update = returnFromTheSmsAppUntilTheUpdate(scenario, 1);
        assertNotNull("update request after the return", update);
        assertEquals("{\"ids\":[1]}", update.getBody().readUtf8());
        intended(hasAction(Intent.ACTION_SENDTO), times(1));
        intended(allOf(hasAction(Intent.ACTION_SENDTO), hasData(Uri.parse("smsto:" + phone(1)))));
    }

    @Test
    public void theClassicLookIsUsedWhenTheNewDesignIsOff() {
        prefs.edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, false).commit();

        try (ActivityScenario<MainActivity> ignored = openMainScreen(str(R.string.entry_id, "2"))) {
            onView(withId(R.id.titleCount)).check(doesNotExist());
            onView(withId(R.id.sendAllButton)).check(matches(withText(str(R.string.test_send))));
        }
    }

    // --- settings and texts

    @Test
    public void aDoubleTapOnTheGearOpensSettingsOnce() {
        try (ActivityScenario<MainActivity> scenario = openMainScreen("BH 12 KLM")) {
            // Two taps before Settings covers the screen
            scenario.onActivity(activity -> {
                View gear = activity.findViewById(R.id.button_settings);
                gear.performClick();
                gear.performClick();
            });
            eventually(() -> onView(withId(R.id.btnSaveSettings)).check(matches(isDisplayed())));
            intended(hasComponent(SettingsActivity.class.getName()), times(1));

            // One Back closes Settings, and the gear works again
            Espresso.pressBack();
            waitForText("BH 12 KLM");
            onView(withId(R.id.button_settings)).perform(click());
            eventually(() -> onView(withId(R.id.btnSaveSettings)).check(matches(isDisplayed())));
            intended(hasComponent(SettingsActivity.class.getName()), times(2));
            Espresso.pressBack();
            waitForText("BH 12 KLM");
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
        Configuration configuration = new Configuration(context().getResources().getConfiguration());
        configuration.setLocale(locale);
        return context().createConfigurationContext(configuration);
    }
}
