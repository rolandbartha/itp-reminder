package net.rolibrt.itp_reminder.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.models.DataEntry;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class DataEntryDto {
    // The same limits as the database columns and the import (VehicleRowRules)
    @Size(max = DataEntry.MAX_PHONE, message = "{entry.phone.tooLong}")
    private String phone;
    @Size(max = DataEntry.MAX_PLATE, message = "{entry.tag.tooLong}")
    private String tag;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) // <input type="date"> needs yyyy-MM-dd
    private LocalDate date;
    /** An empty field arrives as null. The controller keeps a number between MIN_DURATION and MAX_DURATION. */
    @NotNull(message = "{entry.duration.required}")
    private Integer duration = 12;
    private boolean reminded;
    @Size(max = DataEntry.MAX_DETAILS, message = "{entry.details.tooLong}")
    private String details;

    public DataEntryDto(DataEntry entry) {
        this(entry.getPhone(), entry.getTag(), entry.getDate(), entry.getDuration(), entry.isReminded(), entry.getDetails());
    }

    /** The form checks the length of the value that is stored, where a line break is one character. */
    public void setDetails(String details) {
        this.details = DataEntry.cleanDetails(details);
    }
}
