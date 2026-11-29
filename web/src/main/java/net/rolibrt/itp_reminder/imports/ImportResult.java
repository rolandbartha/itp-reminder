package net.rolibrt.itp_reminder.imports;

import java.util.List;

/**
 * The outcome of an import: either every row was saved, or nothing was saved and the problems say why.
 *
 * @param problems all problems, in row order; empty when the import was applied
 * @param imported the number of rows saved
 */
public record ImportResult(List<ImportProblem> problems, int imported) {

    /** The upload has no content: the user chose an empty file or none. */
    public static ImportResult emptyFile() {
        return rejected(List.of(ImportProblem.ofFile("import.problem.emptyFile")));
    }

    static ImportResult rejected(List<ImportProblem> problems) {
        return new ImportResult(problems.stream().sorted(ImportProblem.BY_ROW).toList(), 0);
    }

    static ImportResult applied(int imported) {
        return new ImportResult(List.of(), imported);
    }

    public boolean wasApplied() {
        return problems.isEmpty();
    }
}
