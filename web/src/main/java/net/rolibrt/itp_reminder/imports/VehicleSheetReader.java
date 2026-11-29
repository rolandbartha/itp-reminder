package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.metadata.data.CellData;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.read.listener.ReadListener;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the vehicle sheet of an Excel file in the format of the export: every row, every cell as text.
 * The checks of the cells are in VehicleRowRules.
 */
final class VehicleSheetReader {

    /** The columns without which a row cannot be imported, named as in the exported file. */
    static final List<String> REQUIRED_COLUMNS = List.of("Phone", "Tag", "Date", "Duration");

    private static final int SIGNATURE_LENGTH = 4;
    private static final byte[] ZIP = {0x50, 0x4B, 0x03, 0x04};
    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};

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

    private static String headerText(CellData<?> cell) {
        return cell == null || cell.getStringValue() == null ? "" : cell.getStringValue().strip();
    }

    private static final class Listener implements ReadListener<SheetCells> {
        private final List<SheetRow> rows = new ArrayList<>();
        private final List<ImportProblem> problems = new ArrayList<>();
        private final Set<String> missingColumns = new LinkedHashSet<>();
        private boolean headerRead;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> header, AnalysisContext context) {
            headerRead = true;
            List<String> columns = header.values().stream().map(VehicleSheetReader::headerText).toList();
            REQUIRED_COLUMNS.stream().filter(column -> !columns.contains(column)).forEach(column -> {
                missingColumns.add(column);
                problems.add(ImportProblem.ofFile("import.problem.missingColumn", column));
            });
        }

        @Override
        public void invoke(SheetCells cells, AnalysisContext context) {
            rows.add(new SheetRow(context.readRowHolder().getRowIndex() + 1, cells));
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // Nothing to finish: the rows and problems are complete.
        }
    }
}
