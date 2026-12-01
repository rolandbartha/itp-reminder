package net.rolibrt.itp_reminder.imports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class VehicleRowRulesTest {

    private static SheetRow row(int number, String id, String phone, String tag, String date, String duration,
                                String reminded, String details) {
        SheetCells cells = new SheetCells();
        cells.setId(id);
        cells.setPhone(phone);
        cells.setTag(tag);
        cells.setDate(date);
        cells.setDuration(duration);
        cells.setReminded(reminded);
        cells.setDetails(details);
        return new SheetRow(number, cells);
    }

    private static SheetRow valid(int number, String id, String tag) {
        return row(number, id, "+40744123456", tag, "2025-12-02", "12", "false", null);
    }

    private static SheetRow withDuration(String duration) {
        return row(2, null, "+40744123456", "BH 12 KLM", "2025-12-02", duration, null, null);
    }

    private static List<ImportProblem> check(SheetRow... rows) {
        return VehicleRowRules.check(List.of(rows), Set.of()).problems();
    }

    @Test
    void aCompleteRowHasNoProblemAndGivesTheTypedValues() {
        VehicleRowRules.Result result = VehicleRowRules.check(List.of(
                row(2, "7", "+40744123456", " BH 12 KLM ", "2025-12-02", "36", "TRUE", "x".repeat(2000))), Set.of());

        assertThat(result.problems()).isEmpty();
        assertThat(result.rows()).extracting(row -> row.vehicle().getId(), row -> row.vehicle().getDate(),
                        row -> row.vehicle().getDuration(), row -> row.vehicle().getReminded())
                .containsExactly(tuple(7L, LocalDate.of(2025, 12, 2), 36, true));
    }

    @Test
    void everyEmptyRequiredCellIsAProblem() {
        assertThat(check(row(2, null, " ", "  ", null, "", null, null)))
                .extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey)
                .containsExactly(tuple(2, null, "import.problem.phoneEmpty"),
                        tuple(2, null, "import.problem.plateEmpty"),
                        tuple(2, null, "import.problem.dateEmpty"),
                        tuple(2, null, "import.problem.durationEmpty"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "37", "120"})
    void aDurationOutsideTheFormLimitsIsAProblem(String months) {
        assertThat(check(withDuration(months)))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.durationRange", List.of(months, "1", "36")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "6", "36", "12.0", " 24 "})
    void aWholeDurationInsideTheFormLimitsIsFine(String months) {
        assertThat(check(withDuration(months))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12.5", "one year", "12 months", "99999999999"})
    void aDurationThatIsNotAWholeNumberIsAProblem(String months) {
        assertThat(check(withDuration(months))).extracting(ImportProblem::messageKey)
                .containsExactly("import.problem.badDuration");
    }

    @ParameterizedTest
    @ValueSource(strings = {"yes", "da", "1", "x"})
    void remindedMustBeTrueOrFalse(String reminded) {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", "2025-12-02", "12", reminded, null)))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.badReminded", List.of(reminded)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"02.12.2025", "2025-13-01", "2025/12/02", "Dec 2, 2025"})
    void aDateMustBeYearMonthDay(String date) {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", date, "12", null, null)))
                .extracting(ImportProblem::messageKey).containsExactly("import.problem.badDate");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void anEmptyRemindedCellKeepsTheStoredValue(String reminded) {
        VehicleRowRules.Result result = VehicleRowRules.check(List.of(
                row(2, null, "+40744123456", "BH 12 KLM", "2025-12-02", "12", reminded, null)), Set.of());

        assertThat(result.problems()).isEmpty();
        assertThat(result.rows().get(0).vehicle().getReminded()).isNull();
    }

    @Test
    void anExcelErrorValueIsAProblemInEveryColumn() {
        assertThat(check(row(2, "#N/A", "#REF!", "#VALUE!", "#DIV/0!", "#NUM!", "#name?", "#NULL!")))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.excelError", List.of("Phone", "#REF!")),
                        tuple("import.problem.excelError", List.of("Tag", "#VALUE!")),
                        tuple("import.problem.excelError", List.of("Id", "#N/A")),
                        tuple("import.problem.excelError", List.of("Date", "#DIV/0!")),
                        tuple("import.problem.excelError", List.of("Duration", "#NUM!")),
                        tuple("import.problem.excelError", List.of("Reminded", "#name?")),
                        tuple("import.problem.excelError", List.of("Details", "#NULL!")));
    }

    @Test
    void aPhoneOrPlateLongerThanTheColumnIsAProblem() {
        assertThat(check(row(2, null, "4".repeat(256), "B".repeat(256), "2025-12-02", "12", null, null)))
                .extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.phoneTooLong", List.of("256", "255")),
                        tuple("import.problem.plateTooLong", List.of("256", "255")));
        assertThat(check(row(2, null, "4".repeat(255), "B".repeat(255), "2025-12-02", "12", null, null))).isEmpty();
    }

    @Test
    void detailsLongerThanTheColumnAreAProblem() {
        assertThat(check(row(2, null, "+40744123456", "BH 12 KLM", "2025-12-02", "12", null, "x".repeat(2001))))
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
        assertThat(check(valid(2, "7", "BH 12 KLM"), valid(3, "7.0", "CJ 45 DOR")))
                .extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(3, "import.problem.duplicateId", List.of("2")));
    }

    @Test
    void aMissingColumnIsNotAProblemOfEveryRow() {
        assertThat(VehicleRowRules.check(List.of(withDuration(null)), Set.of("Duration")).problems()).isEmpty();
    }
}
