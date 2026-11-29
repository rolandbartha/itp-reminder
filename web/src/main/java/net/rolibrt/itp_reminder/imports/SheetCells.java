package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import lombok.Getter;
import lombok.Setter;

/**
 * One row of the vehicle sheet, every cell as text, with the column names of the export. Reading text
 * never fails, so VehicleRowRules can check every cell of every row and report all problems at once
 * (typed fields would stop a row at its first unreadable cell).
 */
@Getter
@Setter
public class SheetCells {
    @ExcelProperty("Id")
    private String id;
    @ExcelProperty("Phone")
    private String phone;
    @ExcelProperty("Tag")
    private String tag;
    /** A real Excel date becomes yyyy-MM-dd; a text stays as typed */
    @ExcelProperty("Date")
    @DateTimeFormat("yyyy-MM-dd")
    private String date;
    @ExcelProperty("Duration")
    private String duration;
    @ExcelProperty("Creator")
    private String creator;
    @ExcelProperty("Reminded")
    private String reminded;
    @ExcelProperty("Details")
    private String details;
}
