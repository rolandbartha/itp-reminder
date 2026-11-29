package net.rolibrt.itp_reminder.imports;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static net.rolibrt.itp_reminder.support.Sheets.EXPORT_HEADER;
import static net.rolibrt.itp_reminder.support.Sheets.row;
import static net.rolibrt.itp_reminder.support.Sheets.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class VehicleSheetReaderTest {

    private static VehicleSheet read(byte[] file) {
        try {
            return VehicleSheetReader.read(new ByteArrayInputStream(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void readsTheRowsWithTheRowNumbersThatExcelShows() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(1, "+40744123456", "BH 12 KLM", "2025-12-02", 12, "admin", false, "Dacia"),
                row(null, "+40755000111", "CJ 45 DOR", LocalDate.of(2026, 1, 15), 24, null, true, null)));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.missingColumns()).isEmpty();
        assertThat(sheet.rows()).extracting(SheetRow::number, SheetRow::plate,
                        row -> row.vehicle().getDate(), row -> row.vehicle().getDuration())
                .containsExactly(tuple(2, "BH 12 KLM", LocalDate.of(2025, 12, 2), 12),
                        tuple(3, "CJ 45 DOR", LocalDate.of(2026, 1, 15), 24));
    }

    @Test
    void aCellThatIsNotReadableIsAProblemWithItsRowAndPlate() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(null, "+40744123456", "BH 12 KLM", "02.12.2025", 12, null, false, null),
                row(null, "+40755000111", "CJ 45 DOR", "2026-01-15", "one year", null, false, null),
                row("seven", "+40766000222", "MS 07 ABC", "2026-01-15", 12, null, false, null),
                row(null, "+40777000333", "SB 99 XYZ", "2026-01-15", 12.5, null, false, null),
                row(null, "+40788000444", "AB 01 CDE", "2026-01-15", 12, null, "yes", null),
                row(null, "+40799000555", "TM 22 FGH", "2026-01-15", "6", null, "TRUE", null)));

        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey,
                        problem -> List.of(problem.arguments()))
                .containsExactly(tuple(2, "BH 12 KLM", "import.problem.badDate", List.of("02.12.2025")),
                        tuple(3, "CJ 45 DOR", "import.problem.badDuration", List.of("one year")),
                        tuple(4, "MS 07 ABC", "import.problem.badId", List.of("seven")),
                        // The library would read 12.5 as 12 and "yes" as false without a word
                        tuple(5, "SB 99 XYZ", "import.problem.badDuration", List.of("12.5")),
                        tuple(6, "AB 01 CDE", "import.problem.badReminded", List.of("yes")));
        // The rows around the bad cells are still read; text cells with a number or TRUE are fine
        assertThat(sheet.rows()).extracting(SheetRow::number, row -> row.vehicle().getDuration(), row -> row.vehicle().isReminded())
                .containsExactly(tuple(7, 6, true));
    }

    @Test
    void aMissingColumnIsOneProblemOfTheFile() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date"),
                row("+40744123456", "BH 12 KLM", "2025-12-02")));

        assertThat(sheet.missingColumns()).containsExactly("Duration");
        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey,
                        problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.missingColumn", List.of("Duration")));
        assertThat(sheet.rows()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tag,Date\nBH 12 KLM,2025-12-02", "%PDF-1.7", "PK"})
    void aFileThatIsNotExcelIsOneProblem(String content) {
        // A CSV text, a PDF, a file shorter than the signature
        VehicleSheet sheet = read(content.getBytes(StandardCharsets.UTF_8));

        assertThat(sheet.rows()).isEmpty();
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey).containsExactly("import.problem.notExcel");
    }
}
