package net.rolibrt.itp_reminder.display;

/**
 * The theme and design of one browser. Pages read it as {@code ${display}}.
 *
 * <p>The classic design is the look from before Clarity, and it had no dark mode. So it always
 * uses the light theme, whatever the theme preference is.
 */
public record DisplayPreferences(Theme theme, Design design) {

    public static final DisplayPreferences DEFAULT = new DisplayPreferences(Theme.SYSTEM, Design.CLARITY);

    public boolean clarity() {
        return design == Design.CLARITY;
    }

    /** The theme the page uses: the preference with Clarity, always light with the classic design. */
    public Theme effectiveTheme() {
        return clarity() ? theme : Theme.LIGHT;
    }

    /**
     * Bootstrap's colour mode ({@code data-bs-theme}) for the first paint. For SYSTEM, theme.js
     * changes it to "dark" before the page shows when the device uses a dark theme.
     */
    public String colorMode() {
        return effectiveTheme() == Theme.DARK ? "dark" : "light";
    }

    /** The CSS class on {@code <body>}: "ui-clarity" or "ui-classic". */
    public String bodyClass() {
        return "ui-" + design.value();
    }
}
