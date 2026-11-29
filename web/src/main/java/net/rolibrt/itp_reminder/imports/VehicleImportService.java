package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.imports.VehicleRowRules.CheckedRow;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.services.WebUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Imports the vehicles of an Excel file, all or nothing: every row is checked first, and a single
 * problem stops the whole import, so the database never holds half a file.
 *
 * <p>A row updates the vehicle with its Id. A row without a known Id updates the vehicle with its plate,
 * as the Add form does, or else adds a new vehicle.
 */
@Service
public class VehicleImportService {

    private final DataEntryRepository entries;
    private final WebUserService users;

    public VehicleImportService(DataEntryRepository entries, WebUserService users) {
        this.entries = entries;
        this.users = users;
    }

    @Transactional
    public ImportResult importFile(InputStream file) throws IOException {
        VehicleSheet sheet = VehicleSheetReader.read(file);
        List<ImportProblem> problems = new ArrayList<>(sheet.problems());
        VehicleRowRules.Result checked = VehicleRowRules.check(sheet.rows(), sheet.missingColumns());
        problems.addAll(checked.problems());
        if (problems.isEmpty() && sheet.rows().isEmpty()) {
            problems.add(ImportProblem.ofFile("import.problem.noVehicles"));
        }
        if (!problems.isEmpty()) {
            return rejected(problems);
        }

        List<Target> targets = findTargets(checked.rows(), problems);
        if (!problems.isEmpty()) {
            return rejected(problems);
        }
        entries.saveAll(targets.stream().map(this::apply).toList());
        return ImportResult.applied(targets.size());
    }

    /**
     * Nothing of a rejected file may reach the database, not even a change that loading made (the
     * default duration that DataEntry sets after it loads a row without one).
     */
    private static ImportResult rejected(List<ImportProblem> problems) {
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        return ImportResult.rejected(problems);
    }

    /** The vehicle that each row changes (null: a new vehicle), and the problems that need the database. */
    private List<Target> findTargets(List<CheckedRow> rows, List<ImportProblem> problems) {
        List<Long> ids = rows.stream().map(row -> row.vehicle().getId()).filter(Objects::nonNull).toList();
        Map<Long, DataEntry> byId = entries.findAllById(ids).stream()
                .collect(Collectors.toMap(DataEntry::getId, Function.identity()));
        List<String> plates = rows.stream().map(row -> row.row().plate()).toList();
        Map<String, DataEntry> byPlate = entries.findAllByTagIn(plates).stream()
                .collect(Collectors.toMap(vehicle -> SheetRow.plateKey(vehicle.getTag()), Function.identity(),
                        (first, second) -> first));

        Map<Long, Integer> rowOfVehicle = new HashMap<>();
        List<Target> targets = new ArrayList<>(rows.size());
        for (CheckedRow row : rows) {
            DataEntry owner = byPlate.get(SheetRow.plateKey(row.row().plate()));
            DataEntry vehicle = row.vehicle().getId() == null ? null : byId.get(row.vehicle().getId());
            if (vehicle == null) {
                vehicle = owner;
            } else if (owner != null && !owner.getId().equals(vehicle.getId())) {
                problems.add(ImportProblem.ofRow(row.row(), "import.problem.plateTaken", String.valueOf(owner.getId())));
            }
            if (vehicle != null) {
                Integer first = rowOfVehicle.putIfAbsent(vehicle.getId(), row.row().number());
                if (first != null) {
                    problems.add(ImportProblem.ofRow(row.row(), "import.problem.sameVehicle", String.valueOf(first)));
                }
            }
            targets.add(new Target(row.vehicle(), vehicle));
        }
        return targets;
    }

    private DataEntry apply(Target target) {
        DataEntryCSV values = target.values();
        boolean known = target.vehicle() != null;
        DataEntry vehicle = known ? target.vehicle() : new DataEntry();
        // The creator changes only to a known user named in the file, as before this check existed
        boolean otherCreator = known && vehicle.getCreatedBy() != null
                && !vehicle.getCreatedBy().getUsername().equals(values.getCreator());
        if (vehicle.importCSV(values) && (!known || otherCreator)) {
            users.findByUsername(values.getCreator()).ifPresent(vehicle::setCreatedBy);
        }
        return vehicle;
    }

    /** The checked values of a row and the vehicle they change (null: a new vehicle). */
    private record Target(DataEntryCSV values, DataEntry vehicle) {
    }
}
