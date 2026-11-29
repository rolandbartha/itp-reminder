package net.rolibrt.itp_reminder.display;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class DisplayPreferencesTest {

    @Test
    void theDefaultIsTheSystemThemeWithTheNewDesign() {
        assertThat(DisplayPreferences.DEFAULT).isEqualTo(new DisplayPreferences(Theme.SYSTEM, Design.CLARITY));
    }

    @Test
    void cookieValuesAreLowerCaseNames() {
        assertThat(Theme.parse("dark")).contains(Theme.DARK);
        assertThat(Theme.SYSTEM.value()).isEqualTo("system");
        assertThat(Design.parse("classic")).contains(Design.CLASSIC);
        assertThat(Design.CLARITY.value()).isEqualTo("clarity");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "DARK", "purple", "dark "})
    void unknownValuesAreNotParsed(String value) {
        assertThat(Theme.parse(value)).isEmpty();
        assertThat(Design.parse(value)).isEmpty();
    }

    @Test
    void theNewDesignUsesTheChosenTheme() {
        DisplayPreferences dark = new DisplayPreferences(Theme.DARK, Design.CLARITY);
        DisplayPreferences system = new DisplayPreferences(Theme.SYSTEM, Design.CLARITY);

        assertThat(dark.effectiveTheme()).isEqualTo(Theme.DARK);
        assertThat(dark.colorMode()).isEqualTo("dark");
        // theme.js switches to dark before the first paint when the device is dark
        assertThat(system.effectiveTheme()).isEqualTo(Theme.SYSTEM);
        assertThat(system.colorMode()).isEqualTo("light");
        assertThat(dark.bodyClass()).isEqualTo("ui-clarity");
    }

    @Test
    void theClassicDesignAlwaysUsesTheLightTheme() {
        DisplayPreferences classic = new DisplayPreferences(Theme.DARK, Design.CLASSIC);

        assertThat(classic.clarity()).isFalse();
        assertThat(classic.effectiveTheme()).isEqualTo(Theme.LIGHT);
        assertThat(classic.colorMode()).isEqualTo("light");
        assertThat(classic.bodyClass()).isEqualTo("ui-classic");
    }
}
