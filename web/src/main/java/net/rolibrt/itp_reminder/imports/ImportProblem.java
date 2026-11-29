package net.rolibrt.itp_reminder.imports;

import java.util.Comparator;

/**
 * One reason why a file cannot be imported. The page shows it as "row, plate, problem".
 *
 * @param row        the row number as Excel shows it, or null for a problem of the whole file
 * @param plate      the plate in that row, or null when the row has none
 * @param messageKey the text in messages*.properties
 * @param arguments  the values for the text; numbers are passed as text, so 1234 does not become "1,234"
 */
public record ImportProblem(Integer row, String plate, String messageKey, Object... arguments) {

    /** Problems of the whole file first, then by row. */
    static final Comparator<ImportProblem> BY_ROW =
            Comparator.comparing(ImportProblem::row, Comparator.nullsFirst(Comparator.naturalOrder()));

    static ImportProblem ofFile(String messageKey, Object... arguments) {
        return new ImportProblem(null, null, messageKey, arguments);
    }

    static ImportProblem ofRow(SheetRow row, String messageKey, Object... arguments) {
        return new ImportProblem(row.number(), row.plate(), messageKey, arguments);
    }
}
