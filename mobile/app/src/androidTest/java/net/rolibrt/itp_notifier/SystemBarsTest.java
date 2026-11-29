package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.Window;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

/**
 * The icons of the status bar and the navigation bar stay visible: dark icons on a light bar, light
 * icons on a dark bar, in both designs and both themes. In the new design the navigation bar is light
 * from API 27; without the light navigation bar flag its icons were white on white.
 */
@RunWith(AndroidJUnit4.class)
public class SystemBarsTest {

    private static final int API_LIGHT_NAVIGATION_BAR = Build.VERSION_CODES.O_MR1; // 27
    /** From API 35 the app draws behind the bars and Android ignores the bar colours. */
    private static final int API_EDGE_TO_EDGE = 35;
    private static final List<Class<? extends Activity>> BOTH_SCREENS =
            Arrays.asList(MainActivity.class, SettingsActivity.class);

    @Before
    public void settingsWithoutAServer() {
        TestVariant.requireTestApp(); // before the first change to the settings
        prefs().edit().clear()
                .putString(SettingsActivity.KEY_API_URL, "https://server.test/api")
                .putString(SettingsActivity.KEY_API_KEY, "secret-key")
                .commit();
    }

    @After
    public void followTheSystemThemeAgain() {
        setNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        prefs().edit().clear().commit();
    }

    private static SharedPreferences prefs() {
        return ApplicationProvider.getApplicationContext()
                .getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void setNightMode(int mode) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(mode));
    }

    /** What the window of a screen shows; read on the main thread. */
    private static final class Bars {
        boolean lightStatusBar;
        boolean lightNavigationBar;
        int navigationBarColor;
        int surfaceColor;
        int api26NavigationBarColor;
    }

    @SuppressWarnings("deprecation") // getNavigationBarColor(): Android ignores the colour from API 35
    private static <A extends Activity> Bars barsOf(Class<A> screen, int nightMode, boolean newDesign) {
        prefs().edit().putBoolean(DisplaySettings.KEY_NEW_DESIGN, newDesign).commit();
        setNightMode(nightMode);
        Bars bars = new Bars();
        try (ActivityScenario<A> scenario = ActivityScenario.launch(screen)) {
            scenario.onActivity(activity -> {
                Window window = activity.getWindow();
                WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
                bars.lightStatusBar = controller.isAppearanceLightStatusBars();
                bars.lightNavigationBar = controller.isAppearanceLightNavigationBars();
                bars.navigationBarColor = window.getNavigationBarColor();
                bars.surfaceColor = ContextCompat.getColor(activity, R.color.clarity_surface);
                bars.api26NavigationBarColor = ContextCompat.getColor(activity, R.color.clarity_nav_bar_api26);
            });
        }
        return bars;
    }

    private static boolean lightNavigationBarPossible() {
        return Build.VERSION.SDK_INT >= API_LIGHT_NAVIGATION_BAR;
    }

    private static boolean barColoursApply() {
        return Build.VERSION.SDK_INT < API_EDGE_TO_EDGE;
    }

    @Test
    public void newDesignLightHasDarkIconsOnTheLightBars() {
        for (Class<? extends Activity> screen : BOTH_SCREENS) {
            Bars bars = barsOf(screen, AppCompatDelegate.MODE_NIGHT_NO, true);

            assertTrue(screen.getSimpleName() + " dark status bar icons", bars.lightStatusBar);
            assertEquals(screen.getSimpleName() + " dark navigation bar icons",
                    lightNavigationBarPossible(), bars.lightNavigationBar);
            if (barColoursApply()) {
                // API 26 has only light navigation bar icons, so its bar stays dark
                assertEquals(screen.getSimpleName() + " navigation bar colour",
                        lightNavigationBarPossible() ? bars.surfaceColor : bars.api26NavigationBarColor,
                        bars.navigationBarColor);
            }
        }
    }

    @Test
    public void newDesignDarkHasLightIconsOnTheDarkBars() {
        for (Class<? extends Activity> screen : BOTH_SCREENS) {
            Bars bars = barsOf(screen, AppCompatDelegate.MODE_NIGHT_YES, true);

            assertFalse(screen.getSimpleName() + " light status bar icons", bars.lightStatusBar);
            assertFalse(screen.getSimpleName() + " light navigation bar icons", bars.lightNavigationBar);
            if (barColoursApply()) {
                assertEquals(screen.getSimpleName() + " navigation bar colour", bars.surfaceColor, bars.navigationBarColor);
            }
        }
    }

    @Test
    public void theClassicLookKeepsItsDarkNavigationBar() {
        Bars light = barsOf(MainActivity.class, AppCompatDelegate.MODE_NIGHT_NO, false);
        assertTrue("light theme: dark status bar icons", light.lightStatusBar);
        assertFalse("light theme: light icons on the dark navigation bar", light.lightNavigationBar);

        Bars dark = barsOf(MainActivity.class, AppCompatDelegate.MODE_NIGHT_YES, false);
        assertFalse("dark theme: light status bar icons", dark.lightStatusBar);
        assertFalse("dark theme: light navigation bar icons", dark.lightNavigationBar);
    }
}
