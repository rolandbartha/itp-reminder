package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.exception.ExcelDataConvertException;
import com.alibaba.excel.metadata.data.CellData;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.read.listener.ReadListener;
import net.rolibrt.itp_reminder.dtos.DataEntryCSV;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the vehicle sheet of an Excel file in the format of the export. It keeps every row it can
 * read and makes a problem of every cell it cannot read, so the user sees all problems at once.
 */
final class VehicleSheetReader {

    /** The columns without which a row cannot be imported, named as in the exported file. */
    static final List<String> REQUIRED_COLUMNS = List.of("Phone", "Tag", "Date", "Duration");
    private static final String PLATE_COLUMN = "Tag";
    private static final int SIGNATURE_LENGTH = 4;
    private static final byte[] ZIP = {0x50, 0x4B, 0x03, 0x04};
    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};

    /** The problem text for a cell that cannot be read, by the field in DataEntryCSV. */
    private static final Map<String, String> UNREADABLE_CELL = Map.of(
            "id", "import.problem.badId",
            "date", "import.problem.badDate",
            "duration", "import.problem.badDuration",
            "reminded", "import.problem.badReminded");

    private VehicleSheetReader() {
    }

    static VehicleSheet read(InputStream file) throws IOException {
        BufferedInputStream in = new BufferedInputStream(file);
        if (!looksLikeExcel(in)) {
            return VehicleSheet.unreadable(ImportProblem.ofFile("import.problem.notExcel"));
        }
        Listener listener = new Listener();
        try {
            EasyExcel.read(in, DataEntryCSV.class, listener).sheet().doRead();
        } catch (RuntimeException failure) {
            // Without a header row the file was never a readable sheet. After the header, a failure is a fault here.
            if (listener.headerRead) {
                throw failure;
            }
            return VehicleSheet.unreadable(ImportProblem.ofFile("import.problem.notExcel"));
        }
        return new VehicleSheet(listener.rows, listener.problems, listener.missingColumns);
    }

    /** .xlsx files are ZIP archives and old .xls files OLE2 documents; the library would read any other file as CSV. */
    private static boolean looksLikeExcel(BufferedInputStream in) throws IOException {
        in.mark(SIGNATURE_LENGTH);
        byte[] start = in.readNBytes(SIGNATURE_LENGTH);
        in.reset();
        return Arrays.equals(start, ZIP) || Arrays.equals(start, OLE2);
    }

    /** The text of a cell as the user sees it, for the problem message. */
    static String cellText(CellData<?> cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getStringValue() != null) {
            return cell.getStringValue().strip();
        }
        if (cell.getNumberValue() != null) {
            return cell.getNumberValue().stripTrailingZeros().toPlainString();
        }
        return cell.getBooleanValue() == null ? "" : cell.getBooleanValue().toString().toUpperCase();
    }

    private static final class Listener implements ReadListener<DataEntryCSV> {
        private final List<SheetRow> rows = new ArrayList<>();
        private final List<ImportProblem> problems = new ArrayList<>();
        private final Set<String> missingColumns = new LinkedHashSet<>();
        /** Column index → header name */
        private final Map<Integer, String> columns = new HashMap<>();
        private boolean headerRead;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> header, AnalysisContext context) {
            headerRead = true;
            header.forEach((index, cell) -> columns.put(index, cellText(cell)));
            REQUIRED_COLUMNS.stream().filter(column -> !columns.containsValue(column)).forEach(column -> {
                missingColumns.add(column);
                problems.add(ImportProblem.ofFile("import.problem.missingColumn", column));
            });
        }

        @Override
        public void invoke(DataEntryCSV vehicle, AnalysisContext context) {
            rows.add(new SheetRow(context.readRowHolder().getRowIndex() + 1, vehicle));
        }

        /** A cell that cannot be converted (a text in the Date column, ...): note it and read on. */
        @Override
        public void onException(Exception exception, AnalysisContext context) throws Exception {
            if (!(exception instanceof ExcelDataConvertException cell)) {
                throw exception;
            }
            String field = cell.getExcelContentProperty() == null ? null
                    : cell.getExcelContentProperty().getField().getName();
            String text = cellText(cell.getCellData());
            int row = cell.getRowIndex() + 1;
            String plate = plateInCurrentRow(context);
            String messageKey = UNREADABLE_CELL.get(field);
            problems.add(messageKey == null
                    ? new ImportProblem(row, plate, "import.problem.badCell", text, columns.get(cell.getColumnIndex()))
                    : new ImportProblem(row, plate, messageKey, text));
        }

        /** The row with the bad cell is not converted, so its plate comes from the raw cells. */
        private String plateInCurrentRow(AnalysisContext context) {
            for (Map.Entry<Integer, String> column : columns.entrySet()) {
                if (column.getValue().equals(PLATE_COLUMN)
                        && context.readRowHolder().getCellMap().get(column.getKey()) instanceof CellData<?> cell) {
                    String plate = cellText(cell);
                    return plate.isEmpty() ? null : plate;
                }
            }
            return null;
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // Nothing to finish: the rows and problems are complete.
        }
    }
}
