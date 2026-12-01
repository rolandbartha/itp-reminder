package net.rolibrt.itp_reminder.dtos;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.models.DataEntry;

import java.time.LocalDate;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class DataEntryCSV {
    @ExcelProperty("Id")
    private Long id;
    @ExcelProperty("Phone")
    private String phone;
    @ExcelProperty("Tag")
    private String tag;
    @ExcelProperty(value = "Date")
    @DateTimeFormat("yyyy-MM-dd")
    private LocalDate date;
    @ExcelProperty("Duration")
    private Integer duration;
    @ExcelProperty("Creator")
    private String creator;
    @ExcelProperty("Reminded")
    /** Null when the cell is empty or the column is missing: the import then keeps the stored value. */
    private Boolean reminded;
    @ExcelProperty("Details")
    private String details;

    public DataEntryCSV(DataEntry entry) {
        this(entry.getId(), entry.getPhone(), entry.getTag(), entry.getDate(), entry.getDuration(),
                entry.getCreatedBy() == null ? "" : entry.getCreatedBy().getUsername(), entry.isReminded(), entry.getDetails());
    }
}
