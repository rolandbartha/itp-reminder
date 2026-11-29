package net.rolibrt.itp_reminder.display;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.FlashMap;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every page in Romanian and Hungarian, in both designs: no English text left, no missing text. */
class TranslatedPagesIT extends IntegrationTest {

    /** Scripts, styles and tags; what is left is the visible text. */
    private static final Pattern NOT_TEXT = Pattern.compile("<script\\b.*?</script>|<style\\b.*?</style>|<[^>]+>", Pattern.DOTALL);

    /** English words and phrases of the pages. None of them may show in Hungarian. */
    private static final List<String> ENGLISH = List.of("Save", "Delete", "Edit", "Search", "Reset", "Filters",
            "Username", "Password", "Actions", "Phone", "Expiry", "Status", "Locked", "Unlocked", "Active", "Closed",
            "Valid", "Expired", "Expiring", "Welcome", "Logout", "Log out", "Add New", "Back to", "Page", "Enter the",
            "Two-Factor", "Data Entries", "Manage all", "Import", "Export", "Account", "Settings", "Users", "Home",
            "Details", "Reminded", "Remove", "Verify", "Sign in", "Log in", "Go to", "Something Went Wrong");

    @Autowired
    private WebUserRepository users;

    @Autowired
    private MessageSource messageSource;

    @Autowired
    private MessageSourceProperties messageSourceProperties;

    private static String visibleText(String html) {
        return NOT_TEXT.matcher(html).replaceAll(" ");
    }

    /** The users and the vehicle that the pages show; created once per test. */
    private record PageData(WebUser admin, WebUser maria, DataEntry entry) {
    }

    private PageData pageData() {
        DataEntry entry = data.entryExpiringIn("BH 12 KLM", 4, false);
        entry.setDetails("Dacia");
        return new PageData(data.admin(), data.user("maria", Role.MODERATOR), entry);
    }

    /**
     * New request builders on each call: a MockMvc builder adds cookies and never replaces them, so a
     * builder used twice would send the design cookie of the first use again.
     */
    private Map<String, MockHttpServletRequestBuilder> pages(PageData pageData) {
        WebUser admin = pageData.admin();
        WebUser maria = pageData.maria();
        DataEntry entry = pageData.entry();
        Map<String, MockHttpServletRequestBuilder> pages = new LinkedHashMap<>();
        pages.put("login", get("/login"));
        pages.put("login error", get("/login").param("error", "bad_credentials"));
        pages.put("home", get("/home").with(loggedInAs(admin)));
        pages.put("vehicles", get("/entries").with(loggedInAs(admin)));
        pages.put("add vehicle", get("/entries/add").with(loggedInAs(admin)));
        pages.put("edit vehicle", get("/entries/edit/" + entry.getId()).with(loggedInAs(admin)));
        pages.put("users", get("/users").with(loggedInAs(admin)));
        pages.put("add user", get("/users/add").with(loggedInAs(admin)));
        pages.put("edit user", get("/users/edit/" + maria.getId()).with(loggedInAs(admin)));
        pages.put("settings", get("/admin/settings").with(loggedInAs(admin)));
        pages.put("profile", get("/profile").with(loggedInAs(admin)));
        pages.put("account locked", get("/error/account-locked"));
        pages.put("account closed", get("/error/account-closed"));
        pages.put("403", get("/error/403").with(loggedInAs(admin)));
        pages.put("404", get("/error").with(loggedInAs(admin)).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404));
        pages.put("400", get("/error").with(loggedInAs(admin)).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 400));
        return pages;
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void noEnglishTextIsLeftInHungarian(String design) throws Exception {
        for (Map.Entry<String, MockHttpServletRequestBuilder> page : pages(pageData()).entrySet()) {
            String html = mvc.perform(page.getValue().cookie(new Cookie("lang", "hu"), new Cookie("design", design)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            String text = visibleText(html);

            for (String english : ENGLISH) {
                assertThat(text).as("%s (%s): \"%s\"", page.getKey(), design, english)
                        .doesNotContainPattern(Pattern.compile("\\b" + Pattern.quote(english) + "\\b",
                                Pattern.UNICODE_CHARACTER_CLASS));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "ro", "hu"})
    void noTextIsMissing(String language) throws Exception {
        PageData pageData = pageData();
        for (String design : new String[]{"clarity", "classic"}) {
            for (Map.Entry<String, MockHttpServletRequestBuilder> page : pages(pageData).entrySet()) {
                String html = mvc.perform(page.getValue().cookie(new Cookie("lang", language), new Cookie("design", design)))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();

                assertThat(html).as("%s (%s, %s)", page.getKey(), design, language).doesNotContain("??")
                        .contains(design.equals("clarity") ? "ui-clarity" : "ui-classic");
            }
        }
    }

    @Test
    void formErrorsAreInThePageLanguage() throws Exception {
        String add = mvc.perform(post("/entries/add").with(loggedInAs(data.admin())).with(csrf())
                        .cookie(new Cookie("lang", "ro"))
                        .param("phone", "").param("tag", "").param("date", "").param("details", "a".repeat(2001)))
                .andReturn().getResponse().getContentAsString();

        assertThat(add).contains("Numărul de telefon este obligatoriu!", "Numărul de înmatriculare este obligatoriu!",
                "Data este obligatorie!", "Detaliile pot avea cel mult 2000 de caractere.");

        data.user("maria", Role.MODERATOR);
        String user = mvc.perform(post("/users/add").with(loggedInAs(data.admin())).with(csrf())
                        .cookie(new Cookie("lang", "hu"))
                        .param("username", "maria").param("email", "x@example.test").param("password", "short")
                        .param("roles", "MODERATOR"))
                .andReturn().getResponse().getContentAsString();

        assertThat(user).contains("Ez a felhasználónév már foglalt!", "A jelszó túl gyenge.");
    }

    @Test
    void theProfileShowsTwoStepMessagesInThePageLanguage() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        mvc.perform(get("/profile").with(loggedInAs(maria)));
        FlashMap flash = mvc.perform(post("/2fa/enable").with(loggedInAs(maria)).with(csrf()).param("code", "abc"))
                .andReturn().getFlashMap();

        String page = mvc.perform(get("/profile").with(loggedInAs(maria)).flashAttrs(flash).cookie(new Cookie("lang", "ro")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Format de cod greșit.").doesNotContain("??");
    }

    @Test
    void theRomanianVehicleCountHasDeOnlyWhereRomanianNeedsIt() throws Exception {
        for (int i = 1; i <= 101; i++) {
            data.entryExpiringIn("CJ " + i + " ABC", 100, false);
        }

        String page = mvc.perform(get("/entries").with(loggedInAs(data.admin())).cookie(new Cookie("lang", "ro")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // A choice format alone gives "101 de vehicule"
        assertThat(page).contains("101 vehicule").doesNotContain("101 de vehicule");
    }

    @Test
    void theMessageSourceUsesTheSettingsOfApplicationProperties() {
        assertThat(messageSource).isInstanceOf(PluralMessageSource.class);
        assertThat(messageSourceProperties.isFallbackToSystemLocale()).isFalse();
        // The bean itself: on an English JVM the German check below would pass also with the fallback on
        PluralMessageSource bean = (PluralMessageSource) messageSource;
        assertThat((Boolean) ReflectionTestUtils.invokeMethod(bean, "isFallbackToSystemLocale")).isFalse();
        assertThat((String) ReflectionTestUtils.invokeMethod(bean, "getDefaultEncoding")).isEqualTo("UTF-8");
        assertThat(bean.getBasenameSet()).containsExactly("messages");
        assertThat(messageSource.getMessage("expiry.today", null, Locale.GERMAN)).isEqualTo("Today");
    }

    @Test
    void twoStepLoginMessagesAreInThePageLanguage() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setSecret(new GoogleAuthenticator().createCredentials().getKey());
        maria.setTwoFactorEnabled(true);
        users.save(maria);
        MockHttpSession session = (MockHttpSession) mvc.perform(formLogin("/login").user("maria").password(TestData.PASSWORD))
                .andReturn().getRequest().getSession(false);

        mvc.perform(post("/2fa/enter-code").session(session).with(csrf()).param("code", "12345"));
        String page = mvc.perform(get("/2fa/enter-code").session(session).cookie(new Cookie("lang", "hu")))
                .andReturn().getResponse().getContentAsString();

        // 12345 is a number but not the right code
        assertThat(page).contains("Érvénytelen hitelesítő kód.", "Kétlépéses azonosítás", "Megbízható eszköz 7 napig");
        assertThat(visibleText(page)).doesNotContain("Trust this device", "Verify");
    }
}
