package net.rolibrt.itp_reminder.support;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** Excel files for the import tests, built cell by cell, so a test can put any value in any cell. */
public final class Sheets {

    /** The header of the exported file. */
    public static final List<String> EXPORT_HEADER =
            List.of("Id", "Phone", "Tag", "Date", "Duration", "Creator", "Reminded", "Details");

    private Sheets() {
    }

    /** One row: the values in header order; null leaves the cell empty, a LocalDate becomes a real Excel date. */
    public static List<Object> row(Object... values) {
        return Arrays.asList(values);
    }

    @SafeVarargs
    public static byte[] xlsx(List<String> header, List<Object>... rows) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle date = workbook.createCellStyle();
            date.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd.mm.yyyy"));
            Sheet sheet = workbook.createSheet("Vehicles");
            write(sheet.createRow(0), List.copyOf(header), date);
            for (int i = 0; i < rows.length; i++) {
                write(sheet.createRow(i + 1), rows[i], date);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Row row, List<?> values, CellStyle dateStyle) {
        for (int i = 0; i < values.size(); i++) {
            Object value = values.get(i);
            if (value == null) {
                continue;
            }
            Cell cell = row.createCell(i);
            if (value instanceof Number number) {
                cell.setCellValue(number.doubleValue());
            } else if (value instanceof Boolean flag) {
                cell.setCellValue(flag);
            } else if (value instanceof LocalDate day) {
                cell.setCellValue(day);
                cell.setCellStyle(dateStyle);
            } else {
                cell.setCellValue(value.toString());
            }
        }
    }
}
