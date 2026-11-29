package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class VehicleRowRulesTest {

    private static final LocalDate INSPECTED = LocalDate.of(2025, 12, 2);

    private static SheetRow row(int number, Long id, String phone, String tag, LocalDate date, Integer duration, String details) {
        return new SheetRow(number, new DataEntryCSV(id, phone, tag, date, duration, null, false, details));
    }

    private static SheetRow valid(int number, Long id, String tag) {
        return row(number, id, "+40744123456", tag, INSPECTED, 12, null);
    }

    private static List<ImportProblem> check(SheetRow... rows) {
        return VehicleRowRules.check(List.of(rows), Set.of());
    }

    @Test
    void aCompleteRowHasNoProblem() {
        assertThat(check(valid(2, 7L, "BH 12 KLM"), row(3, null, "+40755000111", "CJ 45 DOR", INSPECTED, 36, "x".repeat(2000))))
                .isEmpty();
    }

    @Test
    void everyEmptyRequiredCellIsAProblem() {
        assertThat(check(row(2, null, " ", "  ", null, null, null)))
                .extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey)
                .containsExactly(tuple(2, null, "import.problem.phoneEmpty"),
                        tuple(2, null, "import.problem.plateEmpty"),
                        tuple(2, null, "import.problem.dateEmpty"),
                        tuple(2, null, "import.problem.durationEmpty"));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 37, 120})
    void aDurationOutsideTheFormLimitsIsAProblem(int months) {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", INSPECTED, months, null)))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.durationRange", List.of(String.valueOf(months), "1", "36")));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6, 36})
    void aDurationInsideTheFormLimitsIsFine(int months) {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", INSPECTED, months, null))).isEmpty();
    }

    @Test
    void detailsLongerThanTheColumnAreAProblem() {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", INSPECTED, 12, "x".repeat(2001))))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.detailsTooLong", List.of("2001", "2000")));
    }

    @Test
    void theSamePlateTwiceIsAProblemOnTheLaterRow() {
        assertThat(check(valid(2, null, "BH 12 KLM"), valid(3, null, "CJ 45 DOR"), valid(4, null, " bh 12 klm ")))
                .extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey,
                        problem -> List.of(problem.arguments()))
                .containsExactly(tuple(4, "bh 12 klm", "import.problem.duplicatePlate", List.of("2")));
    }

    @Test
    void theSameIdTwiceIsAProblemOnTheLaterRow() {
        assertThat(check(valid(2, 7L, "BH 12 KLM"), valid(3, 7L, "CJ 45 DOR")))
                .extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(3, "import.problem.duplicateId", List.of("2")));
    }

    @Test
    void aMissingColumnIsNotAProblemOfEveryRow() {
        SheetRow withoutDuration = row(2, null, "+40744123456", "BH 12 KLM", INSPECTED, null, null);

        assertThat(VehicleRowRules.check(List.of(withoutDuration), Set.of("Duration"))).isEmpty();
    }
}
