package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.models.DataEntry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The checks on the cells of each row: the rules of the vehicle form, plus the ones only a file can
 * break (a cell that is not a date or a number, an Excel error value, the same plate or Id twice).
 * Every cell of every row is checked, so the user sees all problems at once. The checks that need the
 * database are in VehicleImportService.
 */
final class VehicleRowRules {

    /** The values that Excel shows for a formula that failed (for example a VLOOKUP that found nothing). */
    private static final Set<String> EXCEL_ERRORS = Set.of("#N/A", "#VALUE!", "#REF!", "#DIV/0!", "#NUM!",
            "#NAME?", "#NULL!", "#SPILL!", "#CALC!", "#GETTING_DATA");

    /** The rows as typed values, in file order, and the problems; the values count only without problems. */
    record Result(List<CheckedRow> rows, List<ImportProblem> problems) {
    }

    /** A row with its typed values. */
    record CheckedRow(SheetRow row, DataEntryCSV vehicle) {
    }

    private VehicleRowRules() {
    }

    static Result check(List<SheetRow> rows, Set<String> missingColumns) {
        List<ImportProblem> problems = new ArrayList<>();
        List<CheckedRow> checked = new ArrayList<>(rows.size());
        Map<String, Integer> rowOfPlate = new HashMap<>();
        Map<Long, Integer> rowOfId = new HashMap<>();
        for (SheetRow row : rows) {
            Cells cells = new Cells(row, missingColumns, problems);
            String phone = cells.text("Phone", row.cells().getPhone(), true, DataEntry.MAX_PHONE);
            String plate = cells.text("Tag", row.cells().getTag(), true, DataEntry.MAX_PLATE);
            Long id = cells.id();
            LocalDate date = cells.date();
            Integer duration = cells.duration();
            Boolean reminded = cells.reminded();
            String creator = cells.text("Creator", row.cells().getCreator(), false, Integer.MAX_VALUE);
            String details = cells.text("Details", row.cells().getDetails(), false, Integer.MAX_VALUE);
            String stored = DataEntry.cleanDetails(details);
            if (stored != null && stored.length() > DataEntry.MAX_DETAILS) {
                cells.problem("import.problem.detailsTooLong", String.valueOf(stored.length()),
                        String.valueOf(DataEntry.MAX_DETAILS));
            }
            if (plate != null) {
                Integer first = rowOfPlate.putIfAbsent(SheetRow.plateKey(plate), row.number());
                if (first != null) {
                    cells.problem("import.problem.duplicatePlate", String.valueOf(first));
                }
            }
            if (id != null) {
                Integer first = rowOfId.putIfAbsent(id, row.number());
                if (first != null) {
                    cells.problem("import.problem.duplicateId", String.valueOf(first));
                }
            }
            checked.add(new CheckedRow(row, new DataEntryCSV(id, phone, plate, date, duration, creator, reminded, details)));
        }
        return new Result(checked, problems);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** Reads the typed values of one row; a cell that cannot be read adds a problem and gives null. */
    private record Cells(SheetRow row, Set<String> missingColumns, List<ImportProblem> problems) {

        void problem(String messageKey, Object... arguments) {
            problems.add(ImportProblem.ofRow(row, messageKey, arguments));
        }

        /**
         * The text of a cell, or null when it is empty or holds an Excel error value. A missing column is
         * one problem of the file, not one problem per row.
         */
        private String cell(String column, String raw) {
            if (isBlank(raw) || missingColumns.contains(column)) {
                return null;
            }
            String text = raw.strip();
            if (EXCEL_ERRORS.contains(text.toUpperCase(Locale.ROOT))) {
                problem("import.problem.excelError", column, text);
                return null;
            }
            return text;
        }

        private boolean emptyAndRequired(String column, String raw) {
            return isBlank(raw) && !missingColumns.contains(column);
        }

        String text(String column, String raw, boolean required, int maxLength) {
            String text = cell(column, raw);
            if (required && emptyAndRequired(column, raw)) {
                problem("Phone".equals(column) ? "import.problem.phoneEmpty" : "import.problem.plateEmpty");
            } else if (text != null && text.length() > maxLength) {
                problem("Phone".equals(column) ? "import.problem.phoneTooLong" : "import.problem.plateTooLong",
                        String.valueOf(text.length()), String.valueOf(maxLength));
            }
            return text;
        }

        Long id() {
            String text = cell("Id", row.cells().getId());
            if (text == null) {
                return null;
            }
            try {
                return new BigDecimal(text).longValueExact();
            } catch (NumberFormatException | ArithmeticException notAWholeNumber) {
                problem("import.problem.badId", text);
                return null;
            }
        }

        LocalDate date() {
            String raw = row.cells().getDate();
            if (emptyAndRequired("Date", raw)) {
                problem("import.problem.dateEmpty");
            }
            String text = cell("Date", raw);
            if (text == null) {
                return null;
            }
            try {
                return LocalDate.parse(text);
            } catch (DateTimeParseException notADate) {
                problem("import.problem.badDate", text);
                return null;
            }
        }

        Integer duration() {
            String raw = row.cells().getDuration();
            if (emptyAndRequired("Duration", raw)) {
                problem("import.problem.durationEmpty");
            }
            String text = cell("Duration", raw);
            if (text == null) {
                return null;
            }
            int months;
            try {
                months = new BigDecimal(text).intValueExact();
            } catch (NumberFormatException | ArithmeticException notAWholeNumber) {
                problem("import.problem.badDuration", text);
                return null;
            }
            if (months < DataEntry.MIN_DURATION || months > DataEntry.MAX_DURATION) {
                problem("import.problem.durationRange", String.valueOf(months),
                        String.valueOf(DataEntry.MIN_DURATION), String.valueOf(DataEntry.MAX_DURATION));
            }
            return months;
        }

        /**
         * TRUE or FALSE in any case. An empty cell or a missing column gives null: the import then keeps
         * the stored value, so a file without the column cannot make reminded vehicles due again.
         */
        Boolean reminded() {
            String text = cell("Reminded", row.cells().getReminded());
            if (text == null) {
                return null;
            }
            if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false")) {
                return Boolean.valueOf(text);
            }
            problem("import.problem.badReminded", text);
            return null;
        }
    }
}
