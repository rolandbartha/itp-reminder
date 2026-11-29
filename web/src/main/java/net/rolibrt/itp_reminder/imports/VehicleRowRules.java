package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.models.DataEntry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The checks on the rows themselves: the same rules as the vehicle form, plus the ones only a file can
 * break (the same plate or Id twice). The checks that need the database are in VehicleImportService.
 */
final class VehicleRowRules {

    private VehicleRowRules() {
    }

    static List<ImportProblem> check(List<SheetRow> rows, Set<String> missingColumns) {
        List<ImportProblem> problems = new ArrayList<>();
        Map<String, Integer> rowOfPlate = new HashMap<>();
        Map<Long, Integer> rowOfId = new HashMap<>();
        for (SheetRow row : rows) {
            DataEntryCSV vehicle = row.vehicle();
            // A missing column is one problem of the file, not one problem per row
            if (!missingColumns.contains("Phone") && isBlank(vehicle.getPhone())) {
                problems.add(ImportProblem.ofRow(row, "import.problem.phoneEmpty"));
            }
            if (!missingColumns.contains("Tag") && row.plate() == null) {
                problems.add(ImportProblem.ofRow(row, "import.problem.plateEmpty"));
            }
            if (!missingColumns.contains("Date") && vehicle.getDate() == null) {
                problems.add(ImportProblem.ofRow(row, "import.problem.dateEmpty"));
            }
            if (!missingColumns.contains("Duration")) {
                checkDuration(row, problems);
            }
            String details = DataEntry.cleanDetails(vehicle.getDetails());
            if (details != null && details.length() > DataEntry.MAX_DETAILS) {
                problems.add(ImportProblem.ofRow(row, "import.problem.detailsTooLong",
                        String.valueOf(details.length()), String.valueOf(DataEntry.MAX_DETAILS)));
            }
            if (row.plate() != null) {
                Integer first = rowOfPlate.putIfAbsent(SheetRow.plateKey(row.plate()), row.number());
                if (first != null) {
                    problems.add(ImportProblem.ofRow(row, "import.problem.duplicatePlate", String.valueOf(first)));
                }
            }
            if (vehicle.getId() != null) {
                Integer first = rowOfId.putIfAbsent(vehicle.getId(), row.number());
                if (first != null) {
                    problems.add(ImportProblem.ofRow(row, "import.problem.duplicateId", String.valueOf(first)));
                }
            }
        }
        return problems;
    }

    private static void checkDuration(SheetRow row, List<ImportProblem> problems) {
        Integer duration = row.vehicle().getDuration();
        if (duration == null) {
            problems.add(ImportProblem.ofRow(row, "import.problem.durationEmpty"));
        } else if (duration < DataEntry.MIN_DURATION || duration > DataEntry.MAX_DURATION) {
            problems.add(ImportProblem.ofRow(row, "import.problem.durationRange", String.valueOf(duration),
                    String.valueOf(DataEntry.MIN_DURATION), String.valueOf(DataEntry.MAX_DURATION)));
        }
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
