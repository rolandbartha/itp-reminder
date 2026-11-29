package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.Test;

public class DisplaySettingsTest {

    @Test
    public void savedValuesMapToTheirTheme() {
        assertEquals(DisplaySettings.Theme.SYSTEM, DisplaySettings.Theme.fromValue("system"));
        assertEquals(DisplaySettings.Theme.LIGHT, DisplaySettings.Theme.fromValue("light"));
        assertEquals(DisplaySettings.Theme.DARK, DisplaySettings.Theme.fromValue("dark"));
    }

    @Test
    public void aMissingOrUnknownValueFollowsTheSystem() {
        assertEquals(DisplaySettings.Theme.SYSTEM, DisplaySettings.Theme.fromValue(null));
        assertEquals(DisplaySettings.Theme.SYSTEM, DisplaySettings.Theme.fromValue(""));
        assertEquals(DisplaySettings.Theme.SYSTEM, DisplaySettings.Theme.fromValue("DARK"));
    }

    @Test
    public void eachThemeSavesTheValueItIsReadFrom() {
        for (DisplaySettings.Theme theme : DisplaySettings.Theme.values()) {
            assertEquals(theme, DisplaySettings.Theme.fromValue(theme.value()));
        }
    }

    @Test
    public void eachThemeUsesTheMatchingNightMode() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, DisplaySettings.Theme.SYSTEM.nightMode());
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, DisplaySettings.Theme.LIGHT.nightMode());
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, DisplaySettings.Theme.DARK.nightMode());
    }
}
