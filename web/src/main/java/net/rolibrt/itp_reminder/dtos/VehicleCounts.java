package net.rolibrt.itp_reminder.dtos;

/** The numbers on the Home page cards. */
public interface VehicleCounts {

    long getTotal();

    /** The expiry day has passed. */
    long getExpired();

    /** The expiry day is today or in the next 7 days. */
    long getExpiringThisWeek();

    /** The expiry day is inside the reminder window (from today). */
    long getExpiringSoon();

    /** Neither expired nor inside the reminder window. */
    default long getValid() {
        return getTotal() - getExpired() - getExpiringSoon();
    }
}
