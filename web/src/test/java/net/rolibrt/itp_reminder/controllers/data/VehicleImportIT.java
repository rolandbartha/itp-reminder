package net.rolibrt.itp_reminder.controllers.data;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.imports.ImportProblem;
import net.rolibrt.itp_reminder.imports.VehicleImportService;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static net.rolibrt.itp_reminder.support.Sheets.EXPORT_HEADER;
import static net.rolibrt.itp_reminder.support.Sheets.row;
import static net.rolibrt.itp_reminder.support.Sheets.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** The Excel import saves all rows or none; when it saves none, the page names every problem. */
class VehicleImportIT extends IntegrationTest {

    private static final LocalDate INSPECTED = LocalDate.of(2025, 12, 2);

    @Autowired
    private DataEntryRepository entries;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private VehicleImportService imports;

    private WebUser moderator;

    @BeforeEach
    void createModerator() {
        moderator = data.user("maria", Role.MODERATOR);
    }

    private ResultActions upload(byte[] file, Cookie... cookies) throws Exception {
        var request = multipart("/entries/import")
                .file(new MockMultipartFile("file", "vehicles.xlsx", "application/octet-stream", file))
                .with(loggedInAs(moderator)).with(csrf());
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mvc.perform(request);
    }

    @SuppressWarnings("unchecked")
    private static List<ImportProblem> problems(MvcResult result) {
        return (List<ImportProblem>) result.getModelAndView().getModel().get("problems");
    }

    private DataEntry stored(String tag) {
        return entries.findByTag(tag).orElseThrow();
    }

    @Test
    void aFileWithProblemsSavesNothingAndNamesEveryProblem() throws Exception {
        DataEntry known = data.entry("BH 12 KLM", INSPECTED, 12, false);

        MvcResult result = upload(xlsx(EXPORT_HEADER,
                row(known.getId(), "+40711111111", "BH 12 KLM", "2025-12-02", 12, null, true, null),
                row(null, "+40755000111", "CJ 45 DOR", "2026-01-15", null, null, false, null),
                row(null, "+40766000222", null, "2026-01-15", 12, null, false, null),
                row(null, "+40777000333", "MS 07 ABC", "15.01.2026", 12, null, false, null)))
                .andExpect(status().isOk())
                .andExpect(view().name("entries/import-problems"))
                .andReturn();

        assertThat(problems(result)).extracting(ImportProblem::row, ImportProblem::plate, ImportProblem::messageKey)
                .containsExactly(tuple(3, "CJ 45 DOR", "import.problem.durationEmpty"),
                        tuple(4, null, "import.problem.plateEmpty"),
                        tuple(5, "MS 07 ABC", "import.problem.badDate"));
        assertThat(result.getResponse().getContentAsString())
                .contains("Import not applied", "CJ 45 DOR", "The duration is empty.", "The plate is empty.",
                        "The date &quot;15.01.2026&quot; is not a date.");
        // The correct first row is not saved either
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
        assertThat(stored("BH 12 KLM").isReminded()).isFalse();
        assertThat(entries.count()).isEqualTo(1);
    }

    @Test
    void aCorrectFileUpdatesByIdOrPlateAndAddsTheRest() throws Exception {
        DataEntry byId = data.entry("BH 12 KLM", INSPECTED, 12, false);
        data.entry("CJ 45 DOR", INSPECTED, 12, false);

        upload(xlsx(EXPORT_HEADER,
                row(byId.getId(), "+40711111111", "BH 12 KLM", "2025-12-02", 24, null, true, "Dacia"),
                // No Id: the plate finds the vehicle, as on the Add form (the case does not matter)
                row(null, "+40722222222", "cj 45 dor", LocalDate.of(2026, 3, 1), 6, null, false, null),
                // Two new rows without Id: before this check the import failed with "Duplicate key null"
                row(null, "+40733333333", "MS 07 ABC", "2026-01-15", 36, "maria", false, null),
                row(null, "+40744444444", "SB 99 XYZ", "2026-01-15", 12, null, false, null)))
                .andExpect(redirectedUrl("/entries"));

        assertThat(entries.count()).isEqualTo(4);
        assertThat(stored("SB 99 XYZ").getPhone()).isEqualTo("+40744444444");
        assertThat(stored("BH 12 KLM")).extracting(DataEntry::getPhone, DataEntry::getDuration, DataEntry::isReminded,
                DataEntry::getDetails).containsExactly("+40711111111", 24, true, "Dacia");
        assertThat(stored("CJ 45 DOR")).extracting(DataEntry::getPhone, DataEntry::getDate, DataEntry::getDuration)
                .containsExactly("+40722222222", LocalDate.of(2026, 3, 1), 6);
        DataEntry added = stored("MS 07 ABC");
        assertThat(added.getDuration()).isEqualTo(36);
        assertThat(added.getCreatedBy().getUsername()).isEqualTo("maria");
    }

    @Test
    void aPlateOfAnotherVehicleIsAProblem() throws Exception {
        DataEntry first = data.entry("BH 12 KLM", INSPECTED, 12, false);
        DataEntry second = data.entry("CJ 45 DOR", INSPECTED, 12, false);

        MvcResult result = upload(xlsx(EXPORT_HEADER,
                row(first.getId(), "+40711111111", "CJ 45 DOR", "2025-12-02", 12, null, false, null)))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(2, "import.problem.plateTaken", List.of(String.valueOf(second.getId()))));
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
    }

    @Test
    void aRowWithoutIdAndARowWithTheIdOfTheSameVehicleAreAProblem() throws Exception {
        DataEntry known = data.entry("BH 12 KLM", INSPECTED, 12, false);

        MvcResult result = upload(xlsx(EXPORT_HEADER,
                row(known.getId(), "+40711111111", "BH 99 NEW", "2025-12-02", 12, null, false, null),
                row(null, "+40722222222", "BH 12 KLM", "2025-12-02", 12, null, false, null)))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::row, ImportProblem::messageKey)
                .containsExactly(tuple(3, "import.problem.sameVehicle"));
        assertThat(entries.findByTag("BH 99 NEW")).isEmpty();
    }

    @Test
    void aFileWithOnlyTheRequiredColumnsChangesThemAndKeepsTheRest() throws Exception {
        DataEntry reminded = data.entry("BH 12 KLM", INSPECTED, 12, true);
        reminded.setDetails("Dacia Logan");
        entries.save(reminded);

        upload(xlsx(List.of("Phone", "Tag", "Date", "Duration"),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12)))
                .andExpect(redirectedUrl("/entries"));

        // Without the Reminded column the vehicle stays reminded, so it is not due again (no second SMS)
        assertThat(stored("BH 12 KLM")).extracting(DataEntry::getPhone, DataEntry::isReminded, DataEntry::getDetails)
                .containsExactly("+40711111111", true, "Dacia Logan");
    }

    @Test
    void anOldExportDoesNotMakeVehiclesDueThatThePhoneAppRemindedSince() throws Exception {
        DataEntry vehicle = data.entry("BH 12 KLM", INSPECTED, 12, false);
        byte[] mondayExport = mvc.perform(post("/entries/export-all").with(loggedInAs(moderator)).with(csrf()))
                .andReturn().getResponse().getContentAsByteArray();
        // Tuesday: the phone app reminds the customer
        mvc.perform(post("/api/update").header("X-API-KEY", "your-secret-api-key")
                        .contentType("application/json").content("{\"ids\":[" + vehicle.getId() + "]}"))
                .andExpect(status().isOk());

        // Wednesday: the Monday export (Reminded = FALSE) is imported again
        upload(mondayExport).andExpect(redirectedUrl("/entries"));

        assertThat(stored("BH 12 KLM").isReminded()).isTrue();
    }

    @Test
    void aMisspelledColumnStopsTheImport() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, true);

        MvcResult result = upload(xlsx(List.of("Phone", "Tag", "Date", "Duration", "reminded"),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12, false)))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey).containsExactly("import.problem.misspelledColumn");
        assertThat(result.getResponse().getContentAsString()).contains("The column &quot;reminded&quot; must be written &quot;Reminded&quot;.");
        assertThat(stored("BH 12 KLM").isReminded()).isTrue();
    }

    @Test
    void aColumnThatIsNotInTheExportStopsTheImportAndIsNamed() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);

        // "Detials": the library would ignore the column, and the details would be lost without a word
        MvcResult result = upload(xlsx(List.of("Phone", "Tag", "Date", "Duration", "Detials"),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan")))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey).containsExactly("import.problem.unknownColumn");
        assertThat(result.getResponse().getContentAsString()).contains("The column &quot;Detials&quot; is not a column of the export.",
                "Id, Phone, Tag, Date, Duration, Creator, Reminded, Details");
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
        assertThat(stored("BH 12 KLM").getDetails()).isNull();
    }

    @Test
    void twoColumnsWithTheSameNameStopTheImportAndTheColumnIsNamedBeforeTheRowProblems() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);
        List<String> header = new ArrayList<>(EXPORT_HEADER);
        header.add("Details");
        // The library reads one Details column and would lose the values of the other without a word
        byte[] file = xlsx(header,
                row(null, "+40711111111", "BH 12 KLM", "2025-12-02", 12, null, false, "Dacia", "Logan"),
                row(null, null, "CJ 45 DOR", "2026-01-15", 12, null, false, null, null));

        MvcResult result = upload(file).andExpect(status().isOk()).andReturn();
        String romanian = upload(file, new Cookie("lang", "ro")).andReturn().getResponse().getContentAsString();

        assertThat(problems(result)).extracting(ImportProblem::row, ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple(null, "import.problem.duplicateColumn", List.of("Details")),
                        tuple(3, "import.problem.phoneEmpty", List.of()));
        assertThat(result.getResponse().getContentAsString())
                .contains("The file has more than one column &quot;Details&quot;. Keep only one column with this name.");
        assertThat(romanian).contains("Fișierul are mai multe coloane „Details”. Păstrează o singură coloană cu acest nume.");
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
        assertThat(stored("BH 12 KLM").getDetails()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"'Details\u3000' | Details[U+3000]", "'Details\u200B' | Details[U+200B]",
            "'Details\uFE0F' | Details[U+FE0F]", "'\u3164Details' | [U+3164]Details"})
    void aColumnNameWithAnInvisibleCharacterThatTheLibraryKeepsStopsTheImportAndShowsTheCharacter(String name, String shown)
            throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);

        // "Details" + U+3000, U+200B, a variation selector or a Hangul filler looks right, but the library
        // would ignore the column and lose the details
        MvcResult result = upload(xlsx(List.of("Phone", "Tag", "Date", "Duration", name),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12, "Dacia Logan")))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey).containsExactly("import.problem.misspelledColumn");
        assertThat(result.getResponse().getContentAsString())
                .contains("The column &quot;" + shown + "&quot; must be written &quot;Details&quot;.");
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
        assertThat(stored("BH 12 KLM").getDetails()).isNull();
    }

    @Test
    void anotherSpellingOfAColumnThatIsReadIsADuplicateColumn() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);

        // "Must be written Tag" would only lead to a second Tag column on the next upload
        MvcResult result = upload(xlsx(List.of("Phone", "Tag", "Date", "Duration", "tag"),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12, "CJ 45 DOR")))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.duplicateColumn", List.of("Tag")));
        assertThat(result.getResponse().getContentAsString())
                .contains("The file has more than one column &quot;Tag&quot;. Keep only one column with this name.");
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");
    }

    @Test
    void twoMisspellingsOfTheSameColumnAreAMisspellingAndADuplicateAndTheCorrectedFileIsImported() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);

        // Two "must be written Tag" problems would lead to two Tag columns on the next upload
        MvcResult result = upload(xlsx(List.of("Phone", "tag", "Date", "Duration", "TAG"),
                row("+40711111111", "BH 12 KLM", "2025-12-02", 12, "BH 12 KLM")))
                .andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey, problem -> List.of(problem.arguments()))
                .containsExactly(tuple("import.problem.misspelledColumn", List.of("tag", "Tag")),
                        tuple("import.problem.duplicateColumn", List.of("Tag")));
        assertThat(result.getResponse().getContentAsString()).contains(
                "The column &quot;tag&quot; must be written &quot;Tag&quot;.",
                "The file has more than one column &quot;Tag&quot;. Keep only one column with this name.");
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40700000000");

        // Both problems followed: "tag" written "Tag", the "TAG" column deleted
        upload(xlsx(List.of("Phone", "Tag", "Date", "Duration"), row("+40711111111", "BH 12 KLM", "2025-12-02", 12)))
                .andExpect(redirectedUrl("/entries"));
        assertThat(stored("BH 12 KLM").getPhone()).isEqualTo("+40711111111");
    }

    @Test
    void aVeryLongPlateOnTheProblemsPageEndsWithAnEllipsisAndKeepsTheFullPlateInItsTitle() throws Exception {
        String plate = "B".repeat(256);

        String page = upload(xlsx(List.of("Phone", "Tag", "Date", "Duration"), row("+40711111111", plate, "2025-12-02", 12)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        // text-truncate with .import-plate's max-width: the Problem column stays on screen
        assertThat(page).containsPattern("<span class=\"import-plate d-inline-block text-truncate[^\"]*\"\\s+title=\""
                + plate + "\">" + plate + "</span>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theFileFieldOfTheProblemsPageCanShrinkToThePhoneWidth(String design) throws Exception {
        String page = upload("not an Excel file".getBytes(StandardCharsets.UTF_8), new Cookie("design", design))
                .andExpect(status().isOk()).andExpect(view().name("entries/import-problems"))
                .andReturn().getResponse().getContentAsString();

        // .import-file (style.css): without min-width 0 the field stuck out of its card at 375 px
        assertThat(page).containsPattern("<input id=\"import-file\" type=\"file\"[^>]* class=\"form-control import-file [^\"]*\"");
    }

    @Test
    void theFileFieldOfTheImportPanelOnTheVehicleListCanShrinkToThePhoneWidth() throws Exception {
        String list = mvc.perform(get("/entries").with(loggedInAs(moderator)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(list).containsPattern("<div class=\"collapse mb-3\" id=\"import-panel\">[\\s\\S]*?"
                + "<input id=\"import-file\" type=\"file\"[^>]* class=\"form-control import-file [^\"]*\"");
    }

    @Test
    void aNewInspectionDateStartsANewReminderCycleAsOnTheAddForm() throws Exception {
        DataEntry known = data.entry("BH 12 KLM", LocalDate.of(2024, 12, 2), 12, true);

        // An exported file in which only the date was changed: Reminded still says TRUE
        upload(xlsx(EXPORT_HEADER, row(known.getId(), "+40700000000", "BH 12 KLM", "2025-12-02", 12, null, true, null)))
                .andExpect(redirectedUrl("/entries"));

        assertThat(stored("BH 12 KLM")).extracting(DataEntry::getDate, DataEntry::isReminded)
                .containsExactly(INSPECTED, false);
    }

    @Test
    void aRejectedImportWritesNothingNotEvenTheDefaultDurationOfLoadedVehicles() throws Exception {
        DataEntry first = data.entry("BH 12 KLM", INSPECTED, 12, false);
        DataEntry second = data.entry("CJ 45 DOR", INSPECTED, 12, false);
        jdbc.update("UPDATE data_entry SET duration = NULL WHERE id = ?", first.getId());

        // The checks load the first vehicle (DataEntry then sets 12 in memory), and the row is rejected
        upload(xlsx(EXPORT_HEADER, row(first.getId(), "+40711111111", "CJ 45 DOR", "2025-12-02", 12, null, false, null)))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT duration FROM data_entry WHERE id = ?", Integer.class, first.getId())).isNull();
        assertThat(jdbc.queryForObject("SELECT phone FROM data_entry WHERE id = ?", String.class, second.getId()))
                .isEqualTo("+40700000000");
    }

    @Test
    void aDatabaseFailureDuringTheSaveRollsBackTheRowsAlreadyWritten() throws Exception {
        DataEntry known = data.entry("BH 12 KLM", INSPECTED, 12, false);
        // The database itself refuses the third row, after the first new row is already inserted
        jdbc.execute("CREATE TRIGGER fail_import BEFORE INSERT ON data_entry FOR EACH ROW "
                + "BEGIN IF NEW.tag = 'FAIL 00 ERR' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test failure'; END IF; END");
        try {
            byte[] file = xlsx(EXPORT_HEADER,
                    row(known.getId(), "+40711111111", "BH 12 KLM", "2025-12-02", 24, null, false, null),
                    row(null, "+40722222222", "CJ 45 DOR", "2026-01-15", 12, null, false, null),
                    row(null, "+40733333333", "FAIL 00 ERR", "2026-01-15", 12, null, false, null));

            assertThatThrownBy(() -> imports.importFile(new ByteArrayInputStream(file))).isInstanceOf(DataAccessException.class);
        } finally {
            jdbc.execute("DROP TRIGGER fail_import");
        }

        assertThat(stored("BH 12 KLM")).extracting(DataEntry::getPhone, DataEntry::getDuration).containsExactly("+40700000000", 12);
        assertThat(entries.findByTag("CJ 45 DOR")).isEmpty();
    }

    @Test
    void anEmptyUploadIsAProblem() throws Exception {
        MvcResult result = upload(new byte[0]).andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey).containsExactly("import.problem.emptyFile");
        assertThat(result.getResponse().getContentAsString()).contains("The file is empty.");
    }

    @Test
    void theProblemsPageIsInThePageLanguage() throws Exception {
        String page = upload(xlsx(EXPORT_HEADER, row(null, "+40755000111", "CJ 45 DOR", "2026-01-15", null, null, false, null)),
                new Cookie("lang", "ro"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Importul nu a fost aplicat", "Durata lipsește.", "CJ 45 DOR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theProblemsPageWorksInBothDesignsAndReturnsToTheListAfterADisplayChange(String design) throws Exception {
        String page = upload(xlsx(EXPORT_HEADER, row(null, null, "CJ 45 DOR", "2026-01-15", 12, null, false, null)),
                new Cookie("design", design))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("id=\"import-problems\"", "The phone number is empty.", "action=\"/entries/import\"")
                // The display menus must not send the user to GET /entries/import, which does not exist
                .doesNotContain("value=\"/entries/import\"");
    }

    @Test
    void aLongListShowsTheFirstHundredProblemsAndTheNumberOfTheOthers() throws Exception {
        List<Object>[] rows = IntStream.range(0, 105)
                .mapToObj(i -> row(null, "+40700000000", "CJ " + i, "2026-01-15", null, null, false, null))
                .toArray(List[]::new);

        MvcResult result = upload(xlsx(EXPORT_HEADER, rows)).andExpect(status().isOk()).andReturn();

        assertThat(problems(result)).hasSize(100);
        assertThat(result.getResponse().getContentAsString()).contains("5 more problems are not shown.");
        assertThat(entries.count()).isZero();
    }
}
