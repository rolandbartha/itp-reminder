package net.rolibrt.itp_reminder.controllers.data;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Adding, editing, deleting, searching, exporting and importing vehicles. */
class EntriesIT extends IntegrationTest {

    private static final LocalDate INSPECTED = LocalDate.of(2025, 12, 2);

    @Autowired
    private DataEntryRepository entries;

    private WebUser moderator;

    @BeforeEach
    void createModerator() {
        moderator = data.user("maria", Role.MODERATOR);
    }

    private ResultActions add(String tag, LocalDate date, int months, String details) throws Exception {
        return mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf())
                .param("phone", "+40744123456")
                .param("tag", tag)
                .param("date", date.toString())
                .param("duration", String.valueOf(months))
                .param("details", details));
    }

    private ResultActions edit(DataEntry entry, String tag, boolean reminded) throws Exception {
        return mvc.perform(post("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)).with(csrf())
                .param("phone", "+40755000111")
                .param("tag", tag)
                .param("date", "2026-01-15")
                .param("duration", "24")
                .param("reminded", String.valueOf(reminded))
                .param("details", "Edited note"));
    }

    private DataEntry stored(String tag) {
        return entries.findByTag(tag).orElseThrow();
    }

    @Test
    void addingAVehicleSavesItWithTheUserWhoAddedIt() throws Exception {
        add("BH 12 KLM", INSPECTED, 12, "Dacia Logan").andExpect(redirectedUrl("/entries"));

        DataEntry entry = stored("BH 12 KLM");
        assertThat(entry.getDate()).isEqualTo(INSPECTED);
        assertThat(entry.getDuration()).isEqualTo(12);
        assertThat(entry.getDetails()).isEqualTo("Dacia Logan");
        assertThat(entry.isReminded()).isFalse();
        assertThat(entry.getCreatedBy().getUsername()).isEqualTo("maria");
    }

    @Test
    void theVehicleFormsGiveThePhoneCheckItsMessageInThePageLanguage() throws Exception {
        DataEntry entry = data.entryExpiringIn("BH 12 KLM", 30, false);
        for (String form : new String[]{"/entries/add", "/entries/edit/" + entry.getId()}) {
            String english = mvc.perform(get(form).with(loggedInAs(moderator)))
                    .andReturn().getResponse().getContentAsString();
            String romanian = mvc.perform(get(form).with(loggedInAs(moderator)).cookie(new Cookie("lang", "ro")))
                    .andReturn().getResponse().getContentAsString();

            // phone.js reads the text from the shared footer
            assertThat(english).as(form).contains("/js/phone", "id=\"script-texts\"",
                    "data-phone-invalid=\"This is not a valid phone number for the chosen country.");
            assertThat(romanian).as(form).contains("data-phone-invalid=\"Acesta nu este un număr de telefon valid");
        }
    }

    @Test
    void theVehicleFormsSayVehicleAsTheMenuDoes() throws Exception {
        DataEntry entry = data.entryExpiringIn("BH 12 KLM", 30, false);

        String add = mvc.perform(get("/entries/add").with(loggedInAs(moderator))).andReturn().getResponse().getContentAsString();
        String edit = mvc.perform(get("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)))
                .andReturn().getResponse().getContentAsString();

        assertThat(add).contains("<title>Add Vehicle</title>", ">Add Vehicle</h2>", "to add a vehicle.").doesNotContain("Data Entry");
        assertThat(edit).contains("<title>Edit Vehicle</title>", ">Edit Vehicle</h2>", "to edit the vehicle.").doesNotContain("Data Entry");
    }

    @Test
    void missingFieldsShowTheFormWithErrors() throws Exception {
        mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf())
                        .param("phone", "").param("tag", "").param("date", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("entries/add"))
                .andExpect(model().attributeHasFieldErrors("entry", "phone", "tag", "date"));
        assertThat(entries.count()).isZero();
    }

    @Test
    void threeYearsStayThreeYears() throws Exception {
        add("BH 12 KLM", INSPECTED, 36, "").andExpect(redirectedUrl("/entries"));

        assertThat(stored("BH 12 KLM").getExpiry()).isEqualTo(LocalDate.of(2028, 12, 2));
    }

    @Test
    void theDurationIsKeptBetweenOneAndThirtySixMonths() throws Exception {
        add("LONG", INSPECTED, 48, "");
        add("ZERO", INSPECTED, 0, "");

        assertThat(stored("LONG").getDuration()).isEqualTo(36);
        assertThat(stored("ZERO").getDuration()).isEqualTo(1);
    }

    @Test
    void addingAKnownPlateWithANewDateStartsANewReminderCycle() throws Exception {
        data.entry("BH 12 KLM", INSPECTED.minusYears(1), 12, true);

        add("BH 12 KLM", INSPECTED, 12, "").andExpect(redirectedUrl("/entries"));

        DataEntry entry = stored("BH 12 KLM");
        assertThat(entry.getDate()).isEqualTo(INSPECTED);
        assertThat(entry.isReminded()).isFalse();
        assertThat(entry.getRemindedAt()).isNull();
        assertThat(entries.count()).isEqualTo(1);
    }

    @Test
    void addingAKnownPlateWithTheSameDateKeepsTheReminder() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, true);

        add("BH 12 KLM", INSPECTED, 12, "New phone number");

        assertThat(stored("BH 12 KLM").isReminded()).isTrue();
    }

    @Test
    void blankDetailsAreStoredAsNoDetails() throws Exception {
        add("BH 12 KLM", INSPECTED, 12, "   ");

        assertThat(stored("BH 12 KLM").getDetails()).isNull();
    }

    @Test
    void detailsLongerThan2000CharactersAreRefused() throws Exception {
        add("BH 12 KLM", INSPECTED, 12, "a".repeat(2001))
                .andExpect(view().name("entries/add"))
                .andExpect(model().attributeHasFieldErrors("entry", "details"));
        assertThat(entries.findByTag("BH 12 KLM")).isEmpty();
    }

    @Test
    void theFormFieldsHaveTheSameLimitsAsTheServer() throws Exception {
        String form = mvc.perform(get("/entries/add").with(loggedInAs(moderator)))
                .andReturn().getResponse().getContentAsString();

        assertThat(openingTag(form, "input", "phone")).contains("maxlength=\"255\"");
        assertThat(openingTag(form, "input", "tag")).contains("maxlength=\"255\"");
        assertThat(openingTag(form, "input", "duration")).contains("min=\"1\"", "max=\"36\"");
        assertThat(openingTag(form, "textarea", "details")).contains("maxlength=\"2000\"");
    }

    @Test
    void aPlateOrPhoneLongerThan255CharactersShowsTheAddFormWithMessages() throws Exception {
        mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf())
                        .param("phone", "+40744123456" + "1".repeat(244))
                        .param("tag", "B".repeat(256))
                        .param("date", INSPECTED.toString())
                        .param("duration", "12"))
                .andExpect(status().isOk())
                .andExpect(view().name("entries/add"))
                .andExpect(model().attributeHasFieldErrors("entry", "phone", "tag"))
                .andExpect(content().string(containsString("The plate can have at most 255 characters.")))
                .andExpect(content().string(containsString("The phone number can have at most 255 characters.")));
        assertThat(entries.count()).isZero();
    }

    @Test
    void aPlateOf255CharactersIsSaved() throws Exception {
        add("B".repeat(255), INSPECTED, 12, "").andExpect(redirectedUrl("/entries"));

        assertThat(entries.findByTag("B".repeat(255))).isPresent();
    }

    @Test
    void aPlateLongerThan255CharactersShowsTheEditFormAndKeepsTheVehicle() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);

        edit(entry, "B".repeat(256), false)
                .andExpect(status().isOk())
                .andExpect(view().name("entries/edit"))
                .andExpect(model().attributeHasFieldErrors("entry", "tag"));
        assertThat(stored("BH 12 KLM").getDuration()).isEqualTo(12);
    }

    @Test
    void aVehicleWithAOneMonthDurationCanBeEditedAndKeepsIt() throws Exception {
        // The import accepts 1 to 36 months; the edit form refused less than 6
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 1, false);

        String form = mvc.perform(get("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)))
                .andReturn().getResponse().getContentAsString();
        assertThat(openingTag(form, "input", "duration")).contains("min=\"1\"", "value=\"1\"");

        mvc.perform(post("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)).with(csrf())
                        .param("phone", "+40755000111").param("tag", "BH 12 KLM").param("date", INSPECTED.toString())
                        .param("duration", "1").param("details", "Changed"))
                .andExpect(redirectedUrl("/entries"));
        assertThat(stored("BH 12 KLM").getDuration()).isEqualTo(1);
        assertThat(stored("BH 12 KLM").getDetails()).isEqualTo("Changed");
    }

    @Test
    void anEmptyDurationShowsTheFormWithAMessage() throws Exception {
        mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf())
                        .param("phone", "+40744123456").param("tag", "BH 12 KLM")
                        .param("date", INSPECTED.toString()).param("duration", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("entries/add"))
                .andExpect(model().attributeHasFieldErrors("entry", "duration"))
                .andExpect(content().string(containsString("A duration is required!")));
        assertThat(entries.count()).isZero();
    }

    @Test
    void aDurationThatIsNotAWholeNumberShowsTheFormWithAMessageInThePageLanguage() throws Exception {
        // <input type="number"> lets a browser send "12.0" or "1e1": numbers, but not an Integer for Spring
        for (String duration : new String[]{"12.0", "1e1"}) {
            mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf()).cookie(new Cookie("lang", "ro"))
                            .param("phone", "+40744123456").param("tag", "BH 12 KLM")
                            .param("date", INSPECTED.toString()).param("duration", duration))
                    .andExpect(status().isOk())
                    .andExpect(view().name("entries/add"))
                    .andExpect(model().attributeHasFieldErrors("entry", "duration"))
                    .andExpect(content().string(containsString("Durata trebuie să fie un număr întreg de luni, de la 1 la 36.")))
                    .andExpect(content().string(not(containsString("Failed to convert"))));
        }
        assertThat(entries.count()).isZero();
    }

    @Test
    void aDateThatIsNotADateShowsTheAddAndEditFormWithAMessageInThePageLanguage() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);
        // The date field of the browser sends only real dates; a hand-made request can send any text
        for (String date : new String[]{"2026-02-30", "abc"}) {
            // The language, the message, the message for an empty date
            for (String[] language : new String[][]{{"en", "Enter a valid date.", "A date is required!"},
                    {"ro", "Introdu o dată validă.", "Data este obligatorie!"}, {"hu", "Adj meg egy érvényes dátumot.", "A dátum kötelező!"}}) {
                mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf()).cookie(new Cookie("lang", language[0]))
                                .param("phone", "+40744123456").param("tag", "CJ 45 DOR")
                                .param("date", date).param("duration", "12"))
                        .andExpect(status().isOk())
                        .andExpect(view().name("entries/add"))
                        .andExpect(model().attributeHasFieldErrorCode("entry", "date", "typeMismatch"))
                        .andExpect(content().string(containsString(language[1])))
                        // Not also "A date is required!": the date is there, but it is not a date
                        .andExpect(content().string(not(containsString(language[2]))))
                        .andExpect(content().string(not(containsString("Failed to convert"))));
                mvc.perform(post("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)).with(csrf())
                                .cookie(new Cookie("lang", language[0]))
                                .param("phone", "+40755000111").param("tag", "BH 12 KLM")
                                .param("date", date).param("duration", "24"))
                        .andExpect(status().isOk())
                        .andExpect(view().name("entries/edit"))
                        .andExpect(model().attributeHasFieldErrorCode("entry", "date", "typeMismatch"))
                        .andExpect(content().string(containsString(language[1])))
                        .andExpect(content().string(not(containsString("Failed to convert"))));
            }
        }
        assertThat(entries.findByTag("CJ 45 DOR")).isEmpty();
        assertThat(stored("BH 12 KLM")).extracting(DataEntry::getPhone, DataEntry::getDate, DataEntry::getDuration)
                .containsExactly("+40700000000", INSPECTED, 12);
    }

    /** The opening tag of the element with this id, for example {@code <input ... id="tag" ...>}. */
    private static String openingTag(String html, String element, String id) {
        Matcher tag = Pattern.compile("<" + element + "\\b[^>]*\\bid=\"" + id + "\"[^>]*>").matcher(html);
        assertThat(tag.find()).as("<%s id=\"%s\">", element, id).isTrue();
        return tag.group();
    }

    @Test
    void aLineBreakInTheDetailsCountsAsOneCharacterAsInTheBrowser() throws Exception {
        // 20 lines of 99 characters: the textarea counts 1999, the browser sends CRLF (2018 characters)
        String details = String.join("\r\n", java.util.Collections.nCopies(20, "a".repeat(99)));

        add("BH 12 KLM", INSPECTED, 12, details).andExpect(redirectedUrl("/entries"));

        assertThat(stored("BH 12 KLM").getDetails()).hasSize(1999).doesNotContain("\r");
    }

    @Test
    void editingAVehicleSavesTheChanges() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);

        edit(entry, "BH 12 KLM", true).andExpect(redirectedUrl("/entries"));

        DataEntry saved = stored("BH 12 KLM");
        assertThat(saved.getPhone()).isEqualTo("+40755000111");
        assertThat(saved.getDate()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(saved.getDuration()).isEqualTo(24);
        assertThat(saved.isReminded()).isTrue();
        assertThat(saved.getDetails()).isEqualTo("Edited note");
    }

    @Test
    void changingThePlateToAnExistingOneKeepsTheFormForThisVehicle() throws Exception {
        data.entry("AAA 111", INSPECTED, 12, false);
        DataEntry other = data.entry("BBB 222", INSPECTED, 12, false);

        edit(other, "AAA 111", false)
                .andExpect(view().name("entries/edit"))
                .andExpect(model().attribute("entryId", other.getId()))
                .andExpect(model().attributeHasFieldErrors("entry", "tag"))
                .andExpect(content().string(containsString("action=\"/entries/edit/" + other.getId() + "\"")));
        assertThat(entries.findById(other.getId())).hasValueSatisfying(entry ->
                assertThat(entry.getTag()).isEqualTo("BBB 222"));
    }

    @Test
    void theEditFormShowsTheInspectionDate() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);

        mvc.perform(get("/entries/edit/" + entry.getId()).with(loggedInAs(moderator)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"2025-12-02\"")));
    }

    @Test
    void deletingAVehicleRemovesIt() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);

        mvc.perform(post("/entries/delete/" + entry.getId()).with(loggedInAs(moderator)).with(csrf()))
                .andExpect(redirectedUrl("/entries"));

        assertThat(entries.findById(entry.getId())).isEmpty();
    }

    @Test
    void changesWithoutTheFormTokenAreRefused() throws Exception {
        mvc.perform(post("/entries/add").with(loggedInAs(moderator))
                        .param("phone", "+40744123456").param("tag", "BH 12 KLM").param("date", "2025-12-02"))
                .andExpect(status().isForbidden());
        assertThat(entries.count()).isZero();
    }

    @Test
    void searchFindsVehiclesByPartOfThePlate() throws Exception {
        data.entry("BH 12 KLM", INSPECTED, 12, false);
        data.entry("CJ 45 DOR", INSPECTED, 12, false);

        mvc.perform(get("/entries/search").with(loggedInAs(moderator)).param("tag", "klm"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BH 12 KLM")))
                .andExpect(content().string(not(containsString("CJ 45 DOR"))));
    }

    @Test
    void anExportedFileCanBeImportedAgain() throws Exception {
        DataEntry entry = data.entry("BH 12 KLM", INSPECTED, 12, false);
        entry.setDetails("Dacia Logan");
        entries.save(entry);
        byte[] file = mvc.perform(post("/entries/export-all").with(loggedInAs(moderator)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        entry.setDetails(null);
        entry.setPhone("+40000000000");
        entries.save(entry);

        mvc.perform(multipart("/entries/import")
                        .file(new MockMultipartFile("file", "entries.xlsx", "application/octet-stream", file))
                        .with(loggedInAs(moderator)).with(csrf()))
                .andExpect(redirectedUrl("/entries"));

        DataEntry imported = stored("BH 12 KLM");
        assertThat(imported.getPhone()).isEqualTo("+40700000000");
        assertThat(imported.getDetails()).isEqualTo("Dacia Logan");
        assertThat(entries.count()).isEqualTo(1);
    }

    private String listed(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/entries/search").with(loggedInAs(moderator));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void theSearchBoxFindsAPlateWithoutSpacesOrAPhone() throws Exception {
        DataEntry plate = data.entry("BH 12 KLM", INSPECTED, 12, false);
        DataEntry other = data.entry("CJ 45 DOR", INSPECTED, 12, false);
        other.setPhone("+40755000111");
        entries.save(other);

        assertThat(listed("query", "bh12klm")).contains("BH 12 KLM").doesNotContain("CJ 45 DOR");
        assertThat(listed("query", "0755 000")).contains("CJ 45 DOR").doesNotContain("BH 12 KLM");
        assertThat(plate.getId()).isNotNull();
    }

    @Test
    void theStatusFilterUsesTheExpiryAndTheReminderWindow() throws Exception {
        data.entryExpiringIn("EXPIRED", -1, false);
        data.entryExpiringIn("TODAY", 0, false);
        // reminder_days = 10, so the window is 11 days (as on Home): 11 days is expiring, 12 is valid
        data.entryExpiringIn("IN-11-DAYS", 11, false);
        data.entryExpiringIn("IN-12-DAYS", 12, false);

        assertThat(listed("status", "expired")).contains("EXPIRED").doesNotContain("TODAY", "IN-11-DAYS", "IN-12-DAYS");
        assertThat(listed("status", "expiring")).contains("TODAY", "IN-11-DAYS").doesNotContain("EXPIRED", "IN-12-DAYS");
        assertThat(listed("status", "valid")).contains("IN-12-DAYS").doesNotContain("EXPIRED", "TODAY", "IN-11-DAYS");
        assertThat(listed("status", "")).contains("EXPIRED", "TODAY", "IN-11-DAYS", "IN-12-DAYS");
    }

    @Test
    void theListCanBeSortedByTheExpiry() throws Exception {
        data.entry("LONG", INSPECTED, 36, false);
        data.entry("SHORT", INSPECTED, 6, false);

        String page = listed("sortBy", "expiryDate", "direction", "asc");

        assertThat(page.indexOf("SHORT")).isPositive().isLessThan(page.indexOf("LONG"));
    }

    @Test
    void exportingWithNothingSelectedReturnsToTheList() throws Exception {
        mvc.perform(post("/entries/export").with(loggedInAs(moderator)).with(csrf()))
                .andExpect(redirectedUrl("/entries"));
    }

    @Test
    void anUnknownSortColumnSortsById() throws Exception {
        data.entry("FIRST", INSPECTED, 12, false);
        data.entry("SECOND", INSPECTED, 12, false);

        String page = listed("sortBy", "createdBy.password", "direction", "asc");

        assertThat(page.indexOf("FIRST")).isPositive().isLessThan(page.indexOf("SECOND"));
    }

    @Test
    void equalValuesKeepOneOrderAcrossPages() throws Exception {
        for (String tag : new String[]{"SAME-A", "SAME-B", "SAME-C", "SAME-D"}) {
            data.entry(tag, INSPECTED, 12, false);
        }

        String first = listed("sortBy", "expiryDate", "direction", "asc", "size", "2", "page", "1");
        String second = listed("sortBy", "expiryDate", "direction", "asc", "size", "2", "page", "2");

        for (String tag : new String[]{"SAME-A", "SAME-B", "SAME-C", "SAME-D"}) {
            assertThat(first.contains(tag) ^ second.contains(tag)).as(tag + " on exactly one page").isTrue();
        }
    }

    @Test
    void aVehicleWithoutADurationIsFilteredAsTwelveMonths() throws Exception {
        DataEntry entry = data.entry("NO-DURATION", LocalDate.now().minusMonths(12).plusDays(3), 12, false);
        entry.setDuration(null);
        entries.save(entry);

        assertThat(listed("status", "expiring")).contains("NO-DURATION");
        assertThat(listed("status", "valid")).doesNotContain("NO-DURATION");
    }

    @Test
    void theFooterButtonsGoToTheNeighbourPages() throws Exception {
        for (String tag : new String[]{"P1", "P2", "P3"}) {
            data.entry(tag, INSPECTED, 12, false);
        }

        String page = listed("size", "1", "page", "2", "sortBy", "id", "direction", "asc");

        assertThat(page).contains("2–2 of 3", "2 / 3")
                .containsPattern("name=\"page\" value=\"1\"[^>]*aria-label=\"Previous\"")
                .containsPattern("name=\"page\" value=\"3\"[^>]*aria-label=\"Next\"");
    }

    @Test
    void aPageAfterTheEndShowsTheLastPageInBothDesigns() throws Exception {
        for (int i = 1; i <= 21; i++) {
            data.entry("P" + i, INSPECTED, 12, false);
        }

        String clarity = listed("size", "10", "page", "999", "sortBy", "id", "direction", "asc");
        String classic = mvc.perform(get("/entries/search").with(loggedInAs(moderator)).cookie(new Cookie("design", "classic"))
                        .param("size", "10").param("page", "999"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Not "9,981–9,980 of 21" and "999 / 3"
        assertThat(clarity).contains("21–21 of 21", "3 / 3", ">P21<").doesNotContain("999 / 3");
        assertThat(listed("size", "10", "page", String.valueOf(Integer.MIN_VALUE))).contains("1–10 of 21", "1 / 3");
        assertThat(classic).contains("Page 3 of 3, Total entries: 21", ">P21<")
                // The search form sends the shown page again
                .contains("type=\"hidden\" name=\"page\" value=\"3\"");
    }
}
