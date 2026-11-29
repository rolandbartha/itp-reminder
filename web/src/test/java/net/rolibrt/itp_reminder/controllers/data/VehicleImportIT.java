package net.rolibrt.itp_reminder.controllers.data;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.imports.ImportProblem;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static net.rolibrt.itp_reminder.support.Sheets.EXPORT_HEADER;
import static net.rolibrt.itp_reminder.support.Sheets.row;
import static net.rolibrt.itp_reminder.support.Sheets.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** The Excel import saves all rows or none; when it saves none, the page names every problem. */
class VehicleImportIT extends IntegrationTest {

    private static final LocalDate INSPECTED = LocalDate.of(2025, 12, 2);

    @Autowired
    private DataEntryRepository entries;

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
                .andExpect(status().isUnprocessableEntity())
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
                .andExpect(status().isUnprocessableEntity()).andReturn();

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
                .andExpect(status().isUnprocessableEntity()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::row, ImportProblem::messageKey)
                .containsExactly(tuple(3, "import.problem.sameVehicle"));
        assertThat(entries.findByTag("BH 99 NEW")).isEmpty();
    }

    @Test
    void anEmptyUploadIsAProblem() throws Exception {
        MvcResult result = upload(new byte[0]).andExpect(status().isUnprocessableEntity()).andReturn();

        assertThat(problems(result)).extracting(ImportProblem::messageKey).containsExactly("import.problem.emptyFile");
        assertThat(result.getResponse().getContentAsString()).contains("The file is empty.");
    }

    @Test
    void theProblemsPageIsInThePageLanguage() throws Exception {
        String page = upload(xlsx(EXPORT_HEADER, row(null, "+40755000111", "CJ 45 DOR", "2026-01-15", null, null, false, null)),
                new Cookie("lang", "ro"))
                .andExpect(status().isUnprocessableEntity()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Importul nu a fost aplicat", "Durata lipsește.", "CJ 45 DOR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void theProblemsPageWorksInBothDesignsAndReturnsToTheListAfterADisplayChange(String design) throws Exception {
        String page = upload(xlsx(EXPORT_HEADER, row(null, null, "CJ 45 DOR", "2026-01-15", 12, null, false, null)),
                new Cookie("design", design))
                .andExpect(status().isUnprocessableEntity()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("id=\"import-problems\"", "The phone number is empty.", "action=\"/entries/import\"")
                // The display menus must not send the user to GET /entries/import, which does not exist
                .doesNotContain("value=\"/entries/import\"");
    }

    @Test
    void aLongListShowsTheFirstHundredProblemsAndTheNumberOfTheOthers() throws Exception {
        List<Object>[] rows = IntStream.range(0, 105)
                .mapToObj(i -> row(null, "+40700000000", "CJ " + i, "2026-01-15", null, null, false, null))
                .toArray(List[]::new);

        MvcResult result = upload(xlsx(EXPORT_HEADER, rows)).andExpect(status().isUnprocessableEntity()).andReturn();

        assertThat(problems(result)).hasSize(100);
        assertThat(result.getResponse().getContentAsString()).contains("5 more problems are not shown.");
        assertThat(entries.count()).isZero();
    }
}
