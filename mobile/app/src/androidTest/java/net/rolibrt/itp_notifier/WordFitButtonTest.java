package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.text.Layout;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Locale;

/**
 * The bottom buttons of the classic look never break a label inside a word. In Hungarian a third of
 * the screen is too narrow for "Beállítások" at the text size of the layout.
 */
@RunWith(AndroidJUnit4.class)
public class WordFitButtonTest {

    private static final int[] BUTTONS = {R.id.selectAllButton, R.id.button_settings, R.id.sendAllButton};
    private static final int[] LABELS = {R.string.select_all, R.string.deselect_all, R.string.settings,
            R.string.send_sms, R.string.test_send};

    @Before
    public void theClassicLook() {
        TestVariant.requireTestApp(); // before the first change to the settings
        context().getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear()
                .putString(SettingsActivity.KEY_API_URL, "https://server.test/api")
                .putString(SettingsActivity.KEY_API_KEY, "secret-key")
                .putBoolean(DisplaySettings.KEY_NEW_DESIGN, false)
                .commit();
    }

    @After
    public void clearTheSettings() {
        context().getSharedPreferences(SettingsActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit();
    }

    private static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private static String text(Locale locale, int id) {
        Configuration configuration = new Configuration(context().getResources().getConfiguration());
        configuration.setLocale(locale);
        return context().createConfigurationContext(configuration).getString(id);
    }

    /** Lays the button out at the width of a classic bottom button, as the layout does. */
    private static Layout layOut(TextView button, String label, int width) {
        button.setText(label);
        button.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        button.layout(0, 0, button.getMeasuredWidth(), button.getMeasuredHeight());
        return button.getLayout();
    }

    private static boolean breaksInsideAWord(Layout layout, String label) {
        for (int line = 0; line < layout.getLineCount() - 1; line++) {
            int end = layout.getLineEnd(line);
            if (!Character.isWhitespace(label.charAt(end - 1)) && !Character.isWhitespace(label.charAt(end))) {
                return true;
            }
        }
        return false;
    }

    private static float sp(Context context, float size) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, context.getResources().getDisplayMetrics());
    }

    @Test
    public void noLabelOfTheThreeLanguagesBreaksInsideAWord() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                int width = activity.findViewById(R.id.button_settings).getWidth();
                assertTrue("the classic bottom buttons are laid out", width > 0);
                // A third of a 360dp phone, less the padding of the screen (2 × 10dp)
                int smallPhone = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, (360 - 20) / 3f,
                        activity.getResources().getDisplayMetrics()));

                // A plain button breaks the Hungarian word on the small phone: the check finds the problem
                String settings = text(new Locale("hu"), R.string.settings);
                MaterialButton plain = new MaterialButton(activity);
                plain.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                assertTrue("a plain button breaks \"" + settings + "\"",
                        breaksInsideAWord(layOut(plain, settings, smallPhone), settings));

                for (int buttonWidth : new int[]{width, smallPhone}) {
                    for (Locale locale : new Locale[]{new Locale("hu"), new Locale("ro"), Locale.ENGLISH}) {
                        for (int id : LABELS) {
                            String label = text(locale, id);
                            WordFitButton button = new WordFitButton(activity);
                            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                            assertFalse(locale + " \"" + label + "\" breaks inside a word at " + buttonWidth + " px",
                                    breaksInsideAWord(layOut(button, label, buttonWidth), label));
                        }
                    }
                }
            });
        }
    }

    @Test
    public void theEnglishLabelsKeepTheTextSizeOfTheLayout() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                for (int id : BUTTONS) {
                    Button button = activity.findViewById(id);
                    assertTrue(button instanceof WordFitButton);
                }
                int width = activity.findViewById(R.id.button_settings).getWidth();
                for (int id : LABELS) {
                    String label = text(Locale.ENGLISH, id);
                    WordFitButton button = new WordFitButton(activity);
                    button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                    layOut(button, label, width);
                    assertEquals("\"" + label + "\"", sp(activity, 17), button.getTextSize(), 0.5f);
                }
            });
        }
    }
}
