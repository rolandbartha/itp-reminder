package net.rolibrt.itp_notifier;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Days until a vehicle's inspection expires, and the filters of the main screen. */
public final class DueDates {

    /** The filter chips on the main screen (new design). */
    public enum Filter {
        ALL,
        /** Expires today, or has already expired. */
        TODAY,
        /** Expires in the next 7 days, or has already expired. */
        THIS_WEEK;

        public boolean matches(long daysLeft) {
            switch (this) {
                case TODAY:
                    return daysLeft <= 0;
                case THIS_WEEK:
                    return daysLeft <= 7;
                default:
                    return true;
            }
        }
    }

    private DueDates() {
    }

    /** Days from today to the expiry: 0 = today, negative = expired that many days ago. */
    public static long daysLeft(LocalDate expiry, LocalDate today) {
        return ChronoUnit.DAYS.between(today, expiry);
    }
}
