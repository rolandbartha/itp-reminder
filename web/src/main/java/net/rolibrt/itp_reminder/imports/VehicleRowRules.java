package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.models.DataEntry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The checks on the cells of each row: the rules of the vehicle form, plus the ones only a file can
 * break (a cell that is not a date or a number, the same plate or Id twice). Every cell of every row is
 * checked, so the user sees all problems at once. The checks that need the database are in
 * VehicleImportService.
 */
final class VehicleRowRules {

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
            Cells cells = new Cells(row, problems);
            // A missing column is one problem of the file, not one problem per row
            String phone = row.cells().getPhone();
            if (!missingColumns.contains("Phone") && isBlank(phone)) {
                cells.problem("import.problem.phoneEmpty");
            }
            if (!missingColumns.contains("Tag") && row.plate() == null) {
                cells.problem("import.problem.plateEmpty");
            }
            Long id = cells.id();
            LocalDate date = missingColumns.contains("Date") ? null : cells.date();
            Integer duration = missingColumns.contains("Duration") ? null : cells.duration();
            boolean reminded = cells.reminded();
            String details = DataEntry.cleanDetails(row.cells().getDetails());
            if (details != null && details.length() > DataEntry.MAX_DETAILS) {
                cells.problem("import.problem.detailsTooLong", String.valueOf(details.length()),
                        String.valueOf(DataEntry.MAX_DETAILS));
            }
            if (row.plate() != null) {
                Integer first = rowOfPlate.putIfAbsent(SheetRow.plateKey(row.plate()), row.number());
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
            checked.add(new CheckedRow(row, new DataEntryCSV(id, phone, row.cells().getTag(), date, duration,
                    row.cells().getCreator(), reminded, row.cells().getDetails())));
        }
        return new Result(checked, problems);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** Reads the typed values of one row; a cell that cannot be read adds a problem and gives null. */
    private record Cells(SheetRow row, List<ImportProblem> problems) {

        void problem(String messageKey, Object... arguments) {
            problems.add(ImportProblem.ofRow(row, messageKey, arguments));
        }

        Long id() {
            String text = row.cells().getId();
            if (isBlank(text)) {
                return null;
            }
            try {
                return new BigDecimal(text.strip()).longValueExact();
            } catch (NumberFormatException | ArithmeticException notAWholeNumber) {
                problem("import.problem.badId", text.strip());
                return null;
            }
        }

        LocalDate date() {
            String text = row.cells().getDate();
            if (isBlank(text)) {
                problem("import.problem.dateEmpty");
                return null;
            }
            try {
                return LocalDate.parse(text.strip());
            } catch (DateTimeParseException notADate) {
                problem("import.problem.badDate", text.strip());
                return null;
            }
        }

        Integer duration() {
            String text = row.cells().getDuration();
            if (isBlank(text)) {
                problem("import.problem.durationEmpty");
                return null;
            }
            int months;
            try {
                months = new BigDecimal(text.strip()).intValueExact();
            } catch (NumberFormatException | ArithmeticException notAWholeNumber) {
                problem("import.problem.badDuration", text.strip());
                return null;
            }
            if (months < DataEntry.MIN_DURATION || months > DataEntry.MAX_DURATION) {
                problem("import.problem.durationRange", String.valueOf(months),
                        String.valueOf(DataEntry.MIN_DURATION), String.valueOf(DataEntry.MAX_DURATION));
            }
            return months;
        }

        /** TRUE/FALSE in any case; an empty cell is false, as in the export of a vehicle never reminded. */
        boolean reminded() {
            String text = row.cells().getReminded();
            if (isBlank(text) || text.strip().equalsIgnoreCase("false")) {
                return false;
            }
            if (text.strip().equalsIgnoreCase("true")) {
                return true;
            }
            problem("import.problem.badReminded", text.strip());
            return false;
        }
    }
}
