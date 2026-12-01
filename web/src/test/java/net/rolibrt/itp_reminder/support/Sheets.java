package net.rolibrt.itp_reminder.support;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Excel files for the import tests, built cell by cell, so a test can put any value in any cell. */
public final class Sheets {

    /** The header of the exported file. */
    public static final List<String> EXPORT_HEADER =
            List.of("Id", "Phone", "Tag", "Date", "Duration", "Creator", "Reminded", "Details");

    /** A number shown in a display format, such as "#,##0" (1,234) or "0000000000" (a leading zero). */
    public record Formatted(double number, String format) {
    }

    /** A cell with an Excel error value, such as #N/A from a VLOOKUP that found nothing. */
    public record Error(FormulaError error) {
    }

    private Sheets() {
    }

    /** One row: the values in header order; null leaves the cell empty, a LocalDate becomes a real Excel date. */
    public static List<Object> row(Object... values) {
        return Arrays.asList(values);
    }

    @SafeVarargs
    public static byte[] xlsx(List<String> header, List<Object>... rows) {
        return write(XSSFWorkbook::new, header, rows);
    }

    /** The old Excel format (.xls, an OLE2 document). */
    @SafeVarargs
    public static byte[] xls(List<String> header, List<Object>... rows) {
        return write(HSSFWorkbook::new, header, rows);
    }

    /**
     * A minimal .xlsx with the given sheetData XML, for cell types that POI does not write, such as an ISO
     * date cell (t="d").
     */
    public static byte[] rawXlsx(String sheetData) {
        String main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        String rels = "http://schemas.openxmlformats.org/package/2006/relationships";
        String officeRels = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        String[][] parts = {
                {"[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                        + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                        + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                        + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                        + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                        + "</Types>"},
                {"_rels/.rels", "<Relationships xmlns=\"" + rels + "\"><Relationship Id=\"rId1\" Type=\"" + officeRels
                        + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"},
                {"xl/workbook.xml", "<workbook xmlns=\"" + main + "\" xmlns:r=\"" + officeRels + "\"><sheets>"
                        + "<sheet name=\"Vehicles\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"},
                {"xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"" + rels + "\"><Relationship Id=\"rId1\" Type=\""
                        + officeRels + "/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>"},
                {"xl/worksheets/sheet1.xml", "<worksheet xmlns=\"" + main + "\"><sheetData>" + sheetData + "</sheetData></worksheet>"},
        };
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String[] part : parts) {
                zip.putNextEntry(new ZipEntry(part[0]));
                zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + part[1]).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SafeVarargs
    private static byte[] write(Supplier<Workbook> newWorkbook, List<String> header, List<Object>... rows) {
        try (Workbook workbook = newWorkbook.get(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Vehicles");
            write(workbook, sheet.createRow(0), List.copyOf(header));
            for (int i = 0; i < rows.length; i++) {
                write(workbook, sheet.createRow(i + 1), rows[i]);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Workbook workbook, Row row, List<?> values) {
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
                cell.setCellStyle(style(workbook, "dd.mm.yyyy"));
            } else if (value instanceof Formatted formatted) {
                cell.setCellValue(formatted.number());
                cell.setCellStyle(style(workbook, formatted.format()));
            } else if (value instanceof Error error) {
                cell.setCellErrorValue(error.error().getCode());
            } else {
                cell.setCellValue(value.toString());
            }
        }
    }

    private static CellStyle style(Workbook workbook, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat(format));
        return style;
    }
}
