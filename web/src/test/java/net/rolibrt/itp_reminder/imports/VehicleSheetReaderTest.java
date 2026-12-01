package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.EasyExcel;
import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.support.Sheets.Error;
import net.rolibrt.itp_reminder.support.Sheets.Formatted;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static net.rolibrt.itp_reminder.support.Sheets.EXPORT_HEADER;
import static net.rolibrt.itp_reminder.support.Sheets.rawXlsx;
import static net.rolibrt.itp_reminder.support.Sheets.row;
import static net.rolibrt.itp_reminder.support.Sheets.xls;
import static net.rolibrt.itp_reminder.support.Sheets.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** Reads real Excel files: the cell types (dates, numbers, TRUE/FALSE) and what the checks make of them. */
class VehicleSheetReaderTest {

    private static VehicleSheet read(byte[] file) {
        try {
            return VehicleSheetReader.read(new ByteArrayInputStream(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void readsEveryCellAsTextWithTheRowNumbersThatExcelShows() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(1, "+40744123456", "BH 12 KLM", "2025-12-02", 12, "admin", false, "Dacia"),
                row(null, "+40755000111", "CJ 45 DOR", LocalDate.of(2026, 1, 15), "24", null, true, null)));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.missingColumns()).isEmpty();
        // A real Excel date (shown as dd.mm.yyyy in the file) becomes yyyy-MM-dd
        assertThat(sheet.rows()).extracting(SheetRow::number, row -> row.cells().getId(), SheetRow::plate,
                        row -> row.cells().getDate(), row -> row.cells().getDuration(), row -> row.cells().getReminded())
                .containsExactly(tuple(2, "1", "BH 12 KLM", "2025-12-02", "12", "false"),
                        tuple(3, null, "CJ 45 DOR", "2026-01-15", "24", "true"));
    }

    @Test
    void everyProblemOfARowIsFoundInOnePass() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(null, "+40744123456", "BH 12 KLM", "2025-12-02", 12, null, false, null),
                row("seven", "", "SB 99 XYZ", "15.01.2026", 12.5, null, "yes", null),
                row(null, "+40788000444", "bh 12 klm", "2026-02-01", "one year", null, "TRUE", null)));

        List<ImportProblem> problems = VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems();

        assertThat(problems).extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey,
                        problem -> List.of(problem.arguments()))
                .containsExactly(
                        tuple(3, "SB 99 XYZ", "import.problem.phoneEmpty", List.of()),
                        tuple(3, "SB 99 XYZ", "import.problem.badId", List.of("seven")),
                        tuple(3, "SB 99 XYZ", "import.problem.badDate", List.of("15.01.2026")),
                        // The library alone would read 12.5 as 12 and "yes" as false without a word
                        tuple(3, "SB 99 XYZ", "import.problem.badDuration", List.of("12.5")),
                        tuple(3, "SB 99 XYZ", "import.problem.badReminded", List.of("yes")),
                        tuple(4, "bh 12 klm", "import.problem.badDuration", List.of("one year")),
                        tuple(4, "bh 12 klm", "import.problem.duplicatePlate", List.of("2")));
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

    @Test
    void aColumnNameWithOtherCaseIsAProblemNotAColumnThatIsQuietlyIgnored() {
        VehicleSheet sheet = read(xlsx(List.of("ID", "Phone", "Tag", "Date", "duration", "reminded"),
                row(1, "+40744123456", "BH 12 KLM", "2025-12-02", 12, false)));

        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.misspelledColumn", List.of("ID", "Id")),
                        tuple("import.problem.misspelledColumn", List.of("duration", "Duration")),
                        tuple("import.problem.misspelledColumn", List.of("reminded", "Reminded")));
        // Duration is reported once, as misspelled: not also as missing, and not as empty in every row
        assertThat(sheet.missingColumns()).containsExactly("Duration");
        assertThat(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems()).isEmpty();
    }

    @Test
    void aColumnThatIsNotInTheExportIsAProblemNotAColumnThatIsQuietlyIgnored() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tagg", "Date", "Duration", "Detials", "Remindd"),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan", true)));

        String columns = "Id, Phone, Tag, Date, Duration, Creator, Reminded, Details";
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.unknownColumn", List.of("Tagg", columns)),
                        tuple("import.problem.unknownColumn", List.of("Detials", columns)),
                        tuple("import.problem.unknownColumn", List.of("Remindd", columns)),
                        tuple("import.problem.missingColumn", List.of("Tag")));
    }

    @Test
    void anExportedFileHasNoProblem() throws IOException {
        byte[] file;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // As EntriesController writes the export
            EasyExcel.write(out, DataEntryCSV.class).sheet("Entries").doWrite(List.of(
                    new DataEntryCSV(1L, "+40744123456", "BH 12 KLM", LocalDate.of(2025, 12, 2), 12, "admin", false, "Dacia"),
                    new DataEntryCSV(2L, "+40755000111", "CJ 45 DOR", LocalDate.of(2026, 1, 15), 24, "", true, null)));
            file = out.toByteArray();
        }

        VehicleSheet sheet = read(file);

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.missingColumns()).isEmpty();
        assertThat(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems()).isEmpty();
        assertThat(sheet.rows()).extracting(SheetRow::plate, row -> row.cells().getDetails())
                .containsExactly(tuple("BH 12 KLM", "Dacia"), tuple("CJ 45 DOR", null));
    }

    /**
     * The library compares the names after String.trim(), which keeps these characters: such a column
     * looks right, but the library does not read it. U+3000 ideographic space, U+2003 em space, U+00A0
     * no-break space, U+200B zero-width space, U+FEFF zero-width no-break space.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'Details\u3000' | 'Details[U+3000]'",
            "'Details\u2003' | 'Details[U+2003]'",
            "'Details\u00A0' | 'Details[U+00A0]'",
            "'Details\u200B' | 'Details[U+200B]'",
            "'\uFEFFDetails' | '[U+FEFF]Details'",
            "'\u3000Details' | '[U+3000]Details'",
            "'details\u3000' | 'details[U+3000]'"})
    void aColumnNameWithASpaceThatTheLibraryKeepsIsAProblemThatShowsTheCharacter(String name, String shown) {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", name),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan")));

        // In quotes, "Details" + U+200B would look like "Details": the code shows the extra character
        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.misspelledColumn", List.of(shown, "Details")));
    }

    /**
     * Characters that are not spaces or format characters for Java but show nothing: variation selectors
     * (U+FE0F, U+E0100), the combining grapheme joiner U+034F, the Hangul fillers U+115F, U+1160, U+3164 and
     * U+FFA0, the blank Braille pattern U+2800.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'Details️' | 'Details[U+FE0F]'",
            "'Details󠄀' | 'Details[U+E0100]'",
            "'Details͏' | 'Details[U+034F]'",
            "'Detailsᅟ' | 'Details[U+115F]'",
            "'Detailsᅠ' | 'Details[U+1160]'",
            "'ㅤDetails' | '[U+3164]Details'",
            "'Detailsﾠ' | 'Details[U+FFA0]'",
            "'Details⠀' | 'Details[U+2800]'"})
    void aColumnNameWithACharacterThatShowsNothingIsAProblemThatShowsTheCharacter(String name, String shown) {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", name),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan")));

        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.misspelledColumn", List.of(shown, "Details")));
    }

    @Test
    void anUnknownColumnShowsItsInvisibleCharactersToo() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", "Det\u200Bails", "Due date"),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan", "2026-12-02")));

        String columns = "Id, Phone, Tag, Date, Duration, Creator, Reminded, Details";
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.unknownColumn", List.of("Det[U+200B]ails", columns)),
                        tuple("import.problem.unknownColumn", List.of("Due date", columns)));
    }

    @Test
    void theShownNameHasTheCodeOfEveryCharacterThatCannotBeSeen() {
        assertThat(VehicleSheetReader.shownName("Details\u200B")).isEqualTo("Details[U+200B]");
        assertThat(VehicleSheetReader.shownName("Due\u00A0date\u2060")).isEqualTo("Due[U+00A0]date[U+2060]");
        // A character outside the Basic Multilingual Plane: U+E0001 language tag
        assertThat(VehicleSheetReader.shownName("Tag\uDB40\uDC01")).isEqualTo("Tag[U+E0001]");
        // A variation selector, a Hangul filler, the blank Braille pattern, the combining grapheme joiner
        assertThat(VehicleSheetReader.shownName("Ta\uFE00g\u3164\u2800\u034F")).isEqualTo("Ta[U+FE00]g[U+3164][U+2800][U+034F]");
        // The normal space and the visible characters stay as they are
        assertThat(VehicleSheetReader.shownName("Due date, \u0103\u00EE\u0219\u021B")).isEqualTo("Due date, \u0103\u00EE\u0219\u021B");
    }

    @Test
    void anotherSpellingOfAColumnThatIsReadIsADuplicateNotAMisspelling() {
        // Written "Tag" as the problem would ask, each of these columns would be a second Tag column
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", "Details", "tag", "Tag\u3000", "DETAILS", "Tag "),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia", "x", "y", "Logan", "z")));

        // One problem for each column, with the name of the column
        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.duplicateColumn", List.of("Tag")),
                        tuple(null, "import.problem.duplicateColumn", List.of("Details")));
        assertThat(sheet.missingColumns()).isEmpty();
    }

    @Test
    void anotherSpellingOfAMisspelledColumnIsADuplicateNotASecondMisspelling() {
        // Written "Tag" and "Reminded" as two "must be written" problems would ask, the next upload would
        // have two Tag and two Reminded columns
        VehicleSheet sheet = read(xlsx(List.of("Phone", "tag", "Date", "Duration", "TAG", "Tag　", "reminded", "Reminded​"),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "x", "y", false, true)));

        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.misspelledColumn", List.of("tag", "Tag")),
                        tuple(null, "import.problem.duplicateColumn", List.of("Tag")),
                        tuple(null, "import.problem.misspelledColumn", List.of("reminded", "Reminded")),
                        tuple(null, "import.problem.duplicateColumn", List.of("Reminded")));
        // Not read, but reported as misspelled: not also as missing
        assertThat(sheet.missingColumns()).containsExactly("Tag");
    }

    @Test
    void aRequiredColumnWithASpaceThatTheLibraryKeepsIsOneProblemNotAnEmptyCellInEveryRow() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag\u3000", "Date", "Duration"),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12),
                row("+40755000111", "CJ 45 DOR", "2025-12-02", 12)));

        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.misspelledColumn", List.of("Tag[U+3000]", "Tag")));
        // Not read, so not checked in the rows (no "The plate is empty." in every row)
        assertThat(sheet.missingColumns()).containsExactly("Tag");
        assertThat(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems()).isEmpty();
    }

    @Test
    void aSpaceThatTheLibraryRemovesIsNotAProblem() {
        VehicleSheet sheet = read(xlsx(List.of(" Phone", "Tag ", "Date\t", "Duration", "  Details  "),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan")));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.missingColumns()).isEmpty();
        assertThat(sheet.rows()).extracting(SheetRow::plate, row -> row.cells().getDetails())
                .containsExactly(tuple("BH 12 KLM", "Dacia Logan"));
    }

    @Test
    void twoColumnsWithTheSameNameAreAProblemThatNamesTheColumn() {
        // The library reads only one of them: the values of the other would be lost
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Details", "Date", "Duration", "Details", " Tag", "Details"),
                row("+40744123456", "BH 12 KLM", "Dacia", "2025-12-02", 12, "Logan", "BH 12 KLM", "1.5 dCi")));

        // One problem for each name, in the order of the columns
        assertThat(sheet.problems()).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.duplicateColumn", List.of("Details")),
                        tuple(null, "import.problem.duplicateColumn", List.of("Tag")));
        assertThat(sheet.missingColumns()).isEmpty();
    }

    @Test
    void aDuplicatedUnknownColumnIsOneProblemAndADuplicatedMisspelledColumnIsADuplicate() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Detials", "Date", "Duration", "Detials", "reminded", "reminded"),
                row("+40744123456", "BH 12 KLM", "Dacia", "2025-12-02", 12, "Logan", false, false)));

        // Both "reminded" columns written "Reminded" would be two Reminded columns
        String columns = "Id, Phone, Tag, Date, Duration, Creator, Reminded, Details";
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.unknownColumn", List.of("Detials", columns)),
                        tuple("import.problem.misspelledColumn", List.of("reminded", "Reminded")),
                        tuple("import.problem.duplicateColumn", List.of("Reminded")));
    }

    @Test
    void theHeaderProblemsComeBeforeTheMissingColumns() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Phone", "Date", "Detials", "Duration"),
                row("+40744123456", "+40744123456", "2025-12-02", "Dacia", 12)));

        assertThat(sheet.problems()).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()).get(0))
                .containsExactly(tuple("import.problem.duplicateColumn", "Phone"),
                        tuple("import.problem.unknownColumn", "Detials"),
                        tuple("import.problem.missingColumn", "Tag"));
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "\u3000", "\u00A0", "\u200B", "\u3164", "\u2800", "\uFE0F"})
    void aHeaderCellThatLooksEmptyIsNotAProblem(String name) {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", name),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "")));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.rows()).hasSize(1);
    }

    @Test
    void theVisiblePartOfANameHasNoSpacesOrInvisibleCharactersAtItsEnds() {
        assertThat(VehicleSheetReader.visiblePart("\u3000\u00A0Details\u200B\uFEFF ")).isEqualTo("Details");
        assertThat(VehicleSheetReader.visiblePart("Due date")).isEqualTo("Due date");
        assertThat(VehicleSheetReader.visiblePart("\u2003\u200B")).isEmpty();
        assertThat(VehicleSheetReader.visiblePart("Tag\uDB40\uDC01")).isEqualTo("Tag");
        assertThat(VehicleSheetReader.visiblePart("\u3164\u115F\u1160Tag\uFFA0\u2800\u034F\uFE0F\uDB40\uDD00")).isEqualTo("Tag");
    }

    @Test
    void aHeaderCellWithoutANameIsNotAProblem() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration", " "),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12, "")));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.rows()).hasSize(1);
    }

    @Test
    void optionalColumnsMayBeMissing() {
        VehicleSheet sheet = read(xlsx(List.of("Phone", "Tag", "Date", "Duration"),
                row("+40744123456", "BH 12 KLM", "2025-12-02", 12)));

        assertThat(sheet.problems()).isEmpty();
        assertThat(sheet.rows()).extracting(row -> row.cells().getId(), row -> row.cells().getReminded())
                .containsExactly(tuple(null, null));
    }

    @Test
    void aHeaderThatIsNotInTheFirstRowIsOneProblem() throws IOException {
        byte[] file;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet();
            Row header = sheet.createRow(1);
            for (int i = 0; i < EXPORT_HEADER.size(); i++) {
                header.createCell(i).setCellValue(EXPORT_HEADER.get(i));
            }
            sheet.createRow(2).createCell(2).setCellValue("BH 12 KLM");
            workbook.write(out);
            file = out.toByteArray();
        }

        VehicleSheet sheet = read(file);

        assertThat(sheet.problems()).extracting(ImportProblem::messageKey).containsExactly("import.problem.headerNotFirst");
        assertThat(sheet.rows()).isEmpty();
    }

    @Test
    void numbersAreReadAsPlainDigitsAndThePhoneKeepsItsDisplayFormat() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(new Formatted(1234, "#,##0"), 40744123456L, "BH 12 KLM", "2025-12-02", new Formatted(12, "0.00"), null, null, null),
                row(null, new Formatted(744123456, "0000000000"), "CJ 45 DOR", "2025-12-02", 12, null, null, null)));

        assertThat(sheet.rows()).extracting(row -> row.cells().getId(), row -> row.cells().getPhone(), row -> row.cells().getDuration())
                .containsExactly(tuple("1234", "40744123456", "12"), tuple(null, "0744123456", "12"));
        assertThat(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems()).isEmpty();
    }

    @Test
    void anExcelErrorCellIsAProblemWithItsColumn() {
        VehicleSheet sheet = read(xlsx(EXPORT_HEADER,
                row(null, new Error(FormulaError.NA), "BH 12 KLM", "2025-12-02", 12, null, null, null)));

        assertThat(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems())
                .extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(2, "BH 12 KLM", "import.problem.excelError", List.of("Phone", "#N/A")));
    }

    @Test
    void theOldXlsFormatIsRefusedAsThePageAsksForXlsx() {
        // The library reads an error value in an .xls file (#N/A) as TRUE, so such files are not read at all
        VehicleSheet sheet = read(xls(EXPORT_HEADER, row(null, "+40744123456", "BH 12 KLM", "2025-12-02", 12, null, true, null)));

        assertThat(sheet.rows()).isEmpty();
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey).containsExactly("import.problem.notExcel");
    }

    @Test
    void aCellTypeTheLibraryCannotReadIsAProblemNotAnErrorPage() {
        // An ISO date cell (t="d"), which some tools write instead of a date number
        String header = String.join("", EXPORT_HEADER.stream().map(name -> "<c t=\"inlineStr\"><is><t>" + name + "</t></is></c>").toList());
        byte[] file = rawXlsx("<row r=\"1\">" + header + "</row>"
                + "<row r=\"2\"><c r=\"B2\" t=\"inlineStr\"><is><t>+40744123456</t></is></c>"
                + "<c r=\"C2\" t=\"inlineStr\"><is><t>BH 12 KLM</t></is></c><c r=\"D2\" t=\"d\"><v>2025-12-02T00:00:00</v></c>"
                + "<c r=\"E2\"><v>12</v></c></row>");

        VehicleSheet sheet = read(file);
        List<ImportProblem> problems = new ArrayList<>(sheet.problems());
        problems.addAll(VehicleRowRules.check(sheet.rows(), sheet.missingColumns()).problems());

        // The user gets a problem with the row, never an error page
        assertThat(problems).extracting(ImportProblem::row, ImportProblem::messageKey)
                .containsExactly(tuple(2, "import.problem.unreadableSheet"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tag,Date\nBH 12 KLM,2025-12-02", "%PDF-1.7", "PK"})
    void aFileThatIsNotExcelIsOneProblem(String content) {
        // A CSV text, a PDF, a file shorter than the signature
        VehicleSheet sheet = read(content.getBytes(StandardCharsets.UTF_8));

        assertThat(sheet.rows()).isEmpty();
        assertThat(sheet.problems()).extracting(ImportProblem::messageKey).containsExactly("import.problem.notExcel");
    }

    @Test
    void aZipFileThatIsNotAWorkbookIsOneProblem() {
        // Starts with the ZIP signature, like a .docx or a .zip
        byte[] zip = {0x50, 0x4B, 0x03, 0x04, 0, 0, 0, 0, 0, 0};

        assertThat(read(zip).problems()).extracting(ImportProblem::messageKey).containsExactly("import.problem.notExcel");
    }
}
