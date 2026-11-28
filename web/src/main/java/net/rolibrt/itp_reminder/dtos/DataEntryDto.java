package net.rolibrt.itp_reminder.dtos;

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
    private String phone;
    private String tag;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) // <input type="date"> needs yyyy-MM-dd
    private LocalDate date;
    private Integer duration = 12;
    private boolean reminded;
    @Size(max = 2000, message = "Details can have at most 2000 characters.")
    private String details;

    public DataEntryDto(DataEntry entry) {
        this(entry.getPhone(), entry.getTag(), entry.getDate(), entry.getDuration(), entry.isReminded(), entry.getDetails());
    }
}
