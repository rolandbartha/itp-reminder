package net.rolibrt.itp_reminder.imports;

import java.util.List;
import java.util.Set;

/**
 * What the reader found in the file.
 *
 * @param rows           the rows that could be read
 * @param problems       the cells that could not be read, a missing column, or a file that is not Excel
 * @param missingColumns the required columns that the file does not have with their exact name; the rows
 *                       are not checked for them, as the file has one problem for each
 */
record VehicleSheet(List<SheetRow> rows, List<ImportProblem> problems, Set<String> missingColumns) {

    static VehicleSheet unreadable(ImportProblem problem) {
        return new VehicleSheet(List.of(), List.of(problem), Set.of());
    }
}
