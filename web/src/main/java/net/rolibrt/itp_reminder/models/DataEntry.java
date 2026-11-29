package net.rolibrt.itp_reminder.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import org.hibernate.annotations.Formula;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "data_entry")
public class DataEntry {
    /** The duration limits in months, for the form and the import. */
    public static final int MIN_DURATION = 1;
    public static final int MAX_DURATION = 36;
    /** The longest details text (the column length). */
    public static final int MAX_DETAILS = 2000;
    /** The longest phone number and plate (the column length). */
    public static final int MAX_PHONE = 255;
    public static final int MAX_PLATE = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = MAX_PHONE)
    private String phone;
    @Column(unique = true, length = MAX_PLATE)
    private String tag;
    private LocalDate date;
    private Integer duration = 12;
    private boolean reminded;
    // When reminded last changed to true. Null when not reminded,
    // or when the entry was reminded before this column existed.
    private Instant remindedAt;

    @ManyToOne
    @JoinColumn(name = "created_by_id")
    private WebUser createdBy;

    // Optional free-text notes about the vehicle
    @Column(length = MAX_DETAILS)
    private String details;

    /**
     * The expiry day computed by the database (MariaDB), so searches can filter and sort by it.
     * Read-only; in Java code use {@link #getExpiry()}, which is the same value.
     */
    @Formula("DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH)")
    @Setter(AccessLevel.NONE)
    private LocalDate expiryDate;

    // PrePersist: the default must be set before the INSERT, or the row keeps NULL
    @PostLoad
    @PrePersist
    public void applyDefaultValues() {
        if (duration == null) {
            duration = 12;
        }
    }

    // Hand-written instead of Lombok's setter, so every change of the flag also updates remindedAt.
    // JPA uses field access here, so loading an entry from the database does not call this.
    public void setReminded(boolean reminded) {
        if (this.reminded != reminded) {
            remindedAt = reminded ? Instant.now() : null;
        }
        this.reminded = reminded;
    }

    public LocalDate getExpiry() {
        return this.date.plusMonths(duration);
    }

    public boolean isExpired() {
        return getExpiry().isBefore(LocalDate.now());
    }

    public boolean isSoon(int days) {
        return !isExpired() && this.date.isBefore(LocalDate.now()
                .minusMonths(duration)
                .plusDays(days));
    }

    public boolean importCSV(DataEntryCSV csv) {
        phone = csv.getPhone();
        if (csv.getDetails() != null) { // an empty cell or a file without the column keeps the details
            setDetails(csv.getDetails());
        }
        tag = csv.getTag();
        LocalDate previousDate = date;
        date = csv.getDate();
        duration = csv.getDuration();
        // A file can mark a vehicle as reminded, but FALSE never clears a stored TRUE: an export made
        // before the phone app sent its SMS would make those vehicles due again (a second SMS). An empty
        // cell or a file without the column keeps the flag. The edit form can clear it.
        if (Boolean.TRUE.equals(csv.getReminded())) {
            setReminded(true);
        }
        if (id != null && !Objects.equals(previousDate, date)) {
            // A new inspection date starts a new reminder cycle, as on the Add form
            setReminded(false);
        }
        boolean noCreator = createdBy == null;
        boolean isNewBlank = csv.getCreator() == null || csv.getCreator().isBlank();
        return noCreator != isNewBlank || !noCreator && !createdBy.getUsername().equals(csv.getCreator());
    }

    public void setDetails(String details) {
        this.details = cleanDetails(details);
    }

    /**
     * The details as they are stored: blank becomes null, so "has details" is a plain null check, and
     * CRLF becomes LF, so the API and the export get plain line breaks. Browsers send textarea line
     * breaks as CRLF but count them as one character, so the length limit applies to this value.
     */
    public static String cleanDetails(String details) {
        return details == null || details.isBlank() ? null : details.strip().replace("\r\n", "\n");
    }
}
