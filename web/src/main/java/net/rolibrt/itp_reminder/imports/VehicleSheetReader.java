package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.exception.ExcelDataConvertException;
import com.alibaba.excel.metadata.Head;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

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

    /**
     * A header name as the library compares it with the column names: after String.trim() (autoTrim).
     * trim() keeps spaces that strip() removes, such as U+3000 and U+2003, so "Details" + U+3000 is not
     * the column Details for the library.
     */
    private static String nameForLibrary(CellData<?> cell) {
        if (cell != null && cell.getStringValue() != null) {
            return cell.getStringValue().trim();
        }
        return text(cell);
    }

    /** The name without the spaces and invisible characters at its ends: no-break spaces, U+3000, U+200B, ... */
    static String visiblePart(String name) {
        int start = 0;
        int end = name.length();
        while (start < end && invisible(name.codePointAt(start))) {
            start += Character.charCount(name.codePointAt(start));
        }
        while (end > start && invisible(name.codePointBefore(end))) {
            end -= Character.charCount(name.codePointBefore(end));
        }
        return name.substring(start, end);
    }

    /**
     * The name for a message: every space other than the normal one and every invisible character as its
     * code, for example "Details[U+200B]". In quotes, a zero-width character cannot be seen at all, and a
     * no-break space looks like a normal space.
     */
    static String shownName(String name) {
        StringBuilder shown = new StringBuilder();
        name.codePoints().forEach(character -> {
            if (character != ' ' && invisible(character)) {
                shown.append(String.format("[U+%04X]", character));
            } else {
                shown.appendCodePoint(character);
            }
        });
        return shown.toString();
    }

    private static boolean invisible(int character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character)
                || Character.getType(character) == Character.FORMAT || Character.isISOControl(character)
                || blankLetterOrMark(character);
    }

    /**
     * Characters that are not spaces or format characters for Java, but that show nothing: the variation
     * selectors (U+FE00 to U+FE0F, U+E0100 to U+E01EF, and the Mongolian ones U+180B to U+180F), the
     * combining grapheme joiner U+034F, the Hangul fillers U+115F, U+1160, U+3164 and U+FFA0, the blank
     * Braille pattern U+2800, the Khmer vowels U+17B4 and U+17B5, and the musical null notehead U+1D159.
     */
    private static boolean blankLetterOrMark(int character) {
        return (character >= 0xFE00 && character <= 0xFE0F) || (character >= 0xE0100 && character <= 0xE01EF)
                || (character >= 0x180B && character <= 0x180F)
                || character == 0x034F || character == 0x115F || character == 0x1160 || character == 0x3164
                || character == 0xFFA0 || character == 0x2800 || character == 0x17B4 || character == 0x17B5
                || character == 0x1D159;
    }

    private static final class Listener implements ReadListener<SheetCells> {
        private final List<SheetRow> rows = new ArrayList<>();
        private final List<ImportProblem> problems = new ArrayList<>();
        private final Set<String> missingColumns = new LinkedHashSet<>();
        /** Column index → header text */
        private final Map<Integer, String> header = new HashMap<>();
        /** Column index → column name, for the columns that the library reads into SheetCells */
        private final Map<Integer, String> readColumns = new HashMap<>();
        private boolean headerRead;
        private boolean headerProblemReported;
        /** The last row read, as Excel shows it (the header is row 1) */
        private int lastRow = 1;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> cells, AnalysisContext context) {
            headerRead = true;
            cells.forEach((index, cell) -> header.put(index, text(cell)));
            readColumns.putAll(columnsTheLibraryReads(context));
            // The library ignores every column that it does not read, with its values. A case error
            // ("reminded"), a typo ("Detials"), a space that trim() keeps ("Details" + U+3000) or a second
            // column with the same name would lose them without a word.
            Set<String> misspelled = new LinkedHashSet<>();
            Set<String> duplicated = new HashSet<>();
            Set<String> reported = new HashSet<>();
            for (Map.Entry<Integer, ReadCellData<?>> cell : new TreeMap<>(cells).entrySet()) {
                String name = nameForLibrary(cell.getValue());
                String visible = visiblePart(name);
                // A header cell that looks empty is not a problem
                if (visible.isEmpty() || readColumns.containsKey(cell.getKey())) {
                    continue;
                }
                Optional<String> spelling = SheetCells.COLUMNS.stream().filter(column -> column.equalsIgnoreCase(visible)).findFirst();
                if (spelling.isPresent() && (readColumns.containsValue(spelling.get()) || misspelled.contains(spelling.get()))) {
                    // "Tag", "tag" or "Tag" + U+3000 next to the Tag column that is read, or "TAG" after a
                    // misspelled "tag": a second Tag column, also after the user corrects the spelling
                    if (duplicated.add(spelling.get())) {
                        problems.add(ImportProblem.ofFile("import.problem.duplicateColumn", spelling.get()));
                    }
                } else if (spelling.isPresent()) {
                    misspelled.add(spelling.get());
                    problems.add(ImportProblem.ofFile("import.problem.misspelledColumn", shownName(name), spelling.get()));
                } else if (reported.add(name)) {
                    // An unknown name that came before has its problem
                    problems.add(ImportProblem.ofFile("import.problem.unknownColumn", shownName(name), String.join(", ", SheetCells.COLUMNS)));
                }
            }
            for (String column : REQUIRED_COLUMNS) {
                if (!readColumns.containsValue(column)) {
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
            return readColumns.entrySet().stream().filter(column -> column.getValue().equals(PLATE_COLUMN)).findFirst()
                    .map(column -> context.readRowHolder().getCellMap().get(column.getKey()))
                    .filter(CellData.class::isInstance).map(cell -> text((CellData<?>) cell)).filter(plate -> !plate.isEmpty());
        }

        /**
         * The columns that the library matched with a field of SheetCells, by its own rules: the name after
         * trim(), and the first of two columns with the same name. It matches them just before invokeHead.
         */
        private static Map<Integer, String> columnsTheLibraryReads(AnalysisContext context) {
            Map<Integer, String> columns = new HashMap<>();
            Map<Integer, Head> matched = context.readSheetHolder().excelReadHeadProperty().getHeadMap();
            matched.forEach((index, head) -> {
                List<String> names = head.getHeadNameList();
                columns.put(index, names.get(names.size() - 1));
            });
            return columns;
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // Nothing to finish: the rows and problems are complete.
        }
    }
}
