package net.rolibrt.itp_reminder.dtos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.models.DataEntry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class DataEntryListDto {
    private Long id;
    private String phone;
    private String tag;
    private LocalDate date;
    private LocalDate expiry;
    private String creator;
    private boolean reminded, expired, soon;
    private String details;
    /** When the phone app sent the reminder (pages only, not in the phone API). */
    @JsonIgnore
    private Instant remindedAt;

    /** @param reminderWindow see DataEntryService.getReminderWindow(): "soon" means inside it */
    public DataEntryListDto(DataEntry entry, int reminderWindow) {
        this(entry.getId(), entry.getPhone(), entry.getTag(), entry.getDate(), entry.getExpiry(),
                entry.getCreatedBy() == null ? "" : entry.getCreatedBy().getUsername(),
                entry.isReminded(), entry.isExpired(), insideWindow(entry.getExpiry(), reminderWindow),
                entry.getDetails(), entry.getRemindedAt());
    }

    /** Not expired, and the expiry is at most "windowDays" days from today (counted in days, like daysLeft). */
    private static boolean insideWindow(LocalDate expiry, int windowDays) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(), expiry);
        return days >= 0 && days <= windowDays;
    }

    // The values below are for the pages only, so the phone API (/api/entries) stays the same.

    /** Days from today to the expiry: 0 on the expiry day, negative after it. */
    @JsonIgnore
    public long getDaysLeft() {
        return ChronoUnit.DAYS.between(LocalDate.now(), expiry);
    }

    /** Whole months from today to the expiry, negative after it. */
    @JsonIgnore
    public long getMonthsLeft() {
        return ChronoUnit.MONTHS.between(LocalDate.now(), expiry);
    }

    /** The day the reminder was sent, in the server's time zone; null when it is not known. */
    @JsonIgnore
    public LocalDate getRemindedOn() {
        return remindedAt == null ? null : remindedAt.atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** How urgent the vehicle is: "danger" from the expiry day, "warn" inside the reminder window, else "ok". */
    @JsonIgnore
    public String getTone() {
        if (getDaysLeft() <= 0) {
            return "danger";
        }
        return soon ? "warn" : "ok";
    }
}
