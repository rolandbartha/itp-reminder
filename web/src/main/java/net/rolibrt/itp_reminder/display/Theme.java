package net.rolibrt.itp_reminder.display;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** The colour theme a visitor chose. SYSTEM follows the light or dark setting of the device. */
public enum Theme {
    SYSTEM, LIGHT, DARK;

    /** The value in the cookie, in forms and in the page: "system", "light" or "dark". */
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The theme for a cookie or form value; empty for a missing or unknown value. */
    public static Optional<Theme> parse(String value) {
        return Arrays.stream(values()).filter(theme -> theme.value().equals(value)).findFirst();
    }
}
