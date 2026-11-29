package net.rolibrt.itp_reminder.display;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** CLARITY is the new design; CLASSIC is the look the app had before it. */
public enum Design {
    CLARITY, CLASSIC;

    /** The value in the cookie and in the page: "clarity" or "classic". */
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The design for a cookie value; empty for a missing or unknown value. */
    public static Optional<Design> parse(String value) {
        return Arrays.stream(values()).filter(design -> design.value().equals(value)).findFirst();
    }
}
