package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.exception.ExcelDataConvertException;
import com.alibaba.excel.metadata.data.CellData;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.read.listener.ReadListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the vehicle sheet of an Excel file in the format of the export: every row, every cell as text.
 * The checks of the cells are in VehicleRowRules.
 */
final class VehicleSheetReader {

    private static final Logger logger = LoggerFactory.getLogger(VehicleSheetReader.class);

    /** The columns without which a row cannot be imported, named as in the exported file. */
    static final List<String> REQUIRED_COLUMNS = List.of("Phone", "Tag", "Date", "Duration");
    private static final String PLATE_COLUMN = "Tag";

    private static final int SIGNATURE_LENGTH = 4;
    private static final byte[] ZIP = {0x50, 0x4B, 0x03, 0x04};

    private VehicleSheetReader() {
    }

    static VehicleSheet read(InputStream file) throws IOException {
        BufferedInputStream in = new BufferedInputStream(file);
        if (!looksLikeExcel(in)) {
            return VehicleSheet.unreadable(ImportProblem.ofFile("import.problem.notExcel"));
        }
        Listener listener = new Listener();
        try {
            EasyExcel.read(in, SheetCells.class, listener).sheet().doRead();
        } catch (RuntimeException failure) {
            if (!listener.headerRead) {
                return VehicleSheet.unreadable(ImportProblem.ofFile("import.problem.notExcel"));
            }
            // A cell type the library does not know (an ISO date cell, ...): a message instead of an error
            // page. Logged as an error: it can also be a fault in this code.
            logger.error("Import: the sheet could not be read after row {}", listener.lastRow, failure);
            listener.problems.add(new ImportProblem(listener.lastRow + 1, null, "import.problem.unreadableSheet"));
        }
        return new VehicleSheet(listener.rows, listener.problems, listener.missingColumns);
    }

    /**
     * .xlsx files are ZIP archives; the library would read any other file as CSV. Old .xls files are
     * refused too, as the page asks for .xlsx: the library reads an error value there (#N/A) as TRUE.
     */
    private static boolean looksLikeExcel(BufferedInputStream in) throws IOException {
        in.mark(SIGNATURE_LENGTH);
        byte[] start = in.readNBytes(SIGNATURE_LENGTH);
        in.reset();
        return Arrays.equals(start, ZIP);
    }

    private static String text(CellData<?> cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getStringValue() != null) {
            return cell.getStringValue().strip();
        }
        return cell.getNumberValue() == null ? "" : cell.getNumberValue().toPlainString();
    }

    private static final class Listener implements ReadListener<SheetCells> {
        private final List<SheetRow> rows = new ArrayList<>();
        private final List<ImportProblem> problems = new ArrayList<>();
        private final Set<String> missingColumns = new LinkedHashSet<>();
        /** Column index → header text */
        private final Map<Integer, String> header = new HashMap<>();
        private boolean headerRead;
        private boolean headerProblemReported;
        /** The last row read, as Excel shows it (the header is row 1) */
        private int lastRow = 1;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> cells, AnalysisContext context) {
            headerRead = true;
            cells.forEach((index, cell) -> header.put(index, text(cell)));
            Set<String> misspelled = new LinkedHashSet<>();
            for (String name : header.values()) {
                if (name.isEmpty() || SheetCells.COLUMNS.contains(name)) {
                    continue;
                }
                // The library reads only the exact names and ignores every other column with its values:
                // a case error ("reminded") or a typo ("Detials") would lose them without a word
                Optional<String> otherCase = SheetCells.COLUMNS.stream().filter(column -> column.equalsIgnoreCase(name)).findFirst();
                if (otherCase.isPresent()) {
                    misspelled.add(otherCase.get());
                    problems.add(ImportProblem.ofFile("import.problem.misspelledColumn", name, otherCase.get()));
                } else {
                    problems.add(ImportProblem.ofFile("import.problem.unknownColumn", name, String.join(", ", SheetCells.COLUMNS)));
                }
            }
            for (String column : REQUIRED_COLUMNS) {
                if (!header.containsValue(column)) {
                    // A misspelled column is not read either, but it has its own problem already
                    missingColumns.add(column);
                    if (!misspelled.contains(column)) {
                        problems.add(ImportProblem.ofFile("import.problem.missingColumn", column));
                    }
                }
            }
        }

        @Override
        public void invoke(SheetCells cells, AnalysisContext context) {
            if (!headerRead) {
                // The library skips an empty first row and then reads the header as data
                if (!headerProblemReported) {
                    headerProblemReported = true;
                    problems.add(ImportProblem.ofFile("import.problem.headerNotFirst"));
                }
                return;
            }
            lastRow = context.readRowHolder().getRowIndex() + 1;
            rows.add(new SheetRow(lastRow, cells));
        }

        /** A cell that cannot be read as text: a problem with its row and column, then the next row. */
        @Override
        public void onException(Exception exception, AnalysisContext context) throws Exception {
            if (!(exception instanceof ExcelDataConvertException cell)) {
                throw exception;
            }
            lastRow = cell.getRowIndex() + 1;
            if (!headerRead) {
                return; // the header is not in row 1, which invoke() reports once
            }
            problems.add(new ImportProblem(cell.getRowIndex() + 1, plateInCurrentRow(context).orElse(null),
                    "import.problem.badCell", text(cell.getCellData()), header.get(cell.getColumnIndex())));
        }

        /** The row with the bad cell is not converted, so its plate comes from the raw cells. */
        private Optional<String> plateInCurrentRow(AnalysisContext context) {
            return header.entrySet().stream().filter(column -> column.getValue().equals(PLATE_COLUMN)).findFirst()
                    .map(column -> context.readRowHolder().getCellMap().get(column.getKey()))
                    .filter(CellData.class::isInstance).map(cell -> text((CellData<?>) cell)).filter(plate -> !plate.isEmpty());
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // Nothing to finish: the rows and problems are complete.
        }
    }
}
