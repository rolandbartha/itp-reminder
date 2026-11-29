package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Device tests change and clear the app's settings. They must run on the "instrumented" build type
 * (app id net.rolibrt.itp_notifier.test), never on the real app, whose settings are on the phone.
 */
@RunWith(AndroidJUnit4.class)
public class TestVariant {

    /** Call it first in every @Before that touches the settings. */
    public static void requireTestApp() {
        String packageName = ApplicationProvider.getApplicationContext().getPackageName();
        assertTrue("Device tests must run on the test app (*.test), not on " + packageName
                + ": use ./gradlew connectedInstrumentedAndroidTest", packageName.endsWith(".test"));
    }

    @Test
    public void theDeviceTestsRunOnTheTestAppNotOnTheRealApp() {
        requireTestApp();
    }
}
