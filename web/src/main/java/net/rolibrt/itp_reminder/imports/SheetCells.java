package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.format.NumberFormat;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * One row of the vehicle sheet, every cell as text, with the column names of the export. Reading text
 * never fails, so VehicleRowRules can check every cell of every row and report all problems at once
 * (typed fields would stop a row at its first unreadable cell).
 */
@Getter
@Setter
public class SheetCells {

    /** The column names of the export, which the import expects with this spelling. */
    static final List<String> COLUMNS = List.of("Id", "Phone", "Tag", "Date", "Duration", "Creator", "Reminded", "Details");
    /** Digits without grouping; the fraction stays, so 12.5 is not read as 12 */
    private static final String PLAIN_NUMBER = "0.##########";

    // The phone keeps the cell's display format: a format such as 0000000000 shows the leading zero.
    /** Number cells as plain digits, not in the cell's display format ("1,234" would not be an Id) */
    @ExcelProperty("Id")
    @NumberFormat(PLAIN_NUMBER)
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
    @NumberFormat(PLAIN_NUMBER)
    private String duration;
    @ExcelProperty("Creator")
    private String creator;
    @ExcelProperty("Reminded")
    private String reminded;
    @ExcelProperty("Details")
    private String details;
}
