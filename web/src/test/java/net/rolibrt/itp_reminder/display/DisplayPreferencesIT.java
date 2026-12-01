package net.rolibrt.itp_reminder.display;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Theme, language and design: saved in cookies, used by every page, changed from the menus and the profile. */
class DisplayPreferencesIT extends IntegrationTest {

    @Autowired
    private WebUserRepository users;

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions save(String... namesAndValues) throws Exception {
        MockHttpServletRequestBuilder request = post("/preferences").with(csrf());
        for (int i = 0; i < namesAndValues.length; i += 2) {
            request.param(namesAndValues[i], namesAndValues[i + 1]);
        }
        return mvc.perform(request);
    }

    @Test
    void withoutChoicesPagesFollowTheDeviceLanguageAndTheme() throws Exception {
        String login = page(get("/login").header("Accept-Language", "ro-RO,ro;q=0.9,en;q=0.8"));

        assertThat(login)
                .containsPattern("<html lang=\"ro\"\\s+data-bs-theme=\"light\" data-theme-preference=\"system\">")
                .contains("<body class=\"ui-clarity\">");
    }

    @Test
    void aLanguageCookieThatDoesNotParseFallsBackToTheBrowserLanguage() throws Exception {
        String login = page(get("/login").header("Accept-Language", "hu").cookie(new Cookie("lang", "ro_RO.UTF-8")));

        assertThat(login).contains("<html lang=\"hu\"");
    }

    @Test
    void withoutABrowserLanguagePagesAreInEnglish() throws Exception {
        assertThat(page(get("/login"))).contains("<html lang=\"en\"");
    }

    @Test
    void aThemeChoiceIsSavedInThisBrowserForAYear() throws Exception {
        MockHttpServletResponse response = save("theme", "dark", "returnTo", "/home")
                .andExpect(redirectedUrl("/home"))
                .andReturn().getResponse();

        Cookie theme = response.getCookie("theme");
        assertThat(theme).isNotNull();
        assertThat(theme.getValue()).isEqualTo("dark");
        assertThat(theme.getMaxAge()).isEqualTo(365 * 24 * 60 * 60);
        assertThat(theme.getPath()).isEqualTo("/");
        assertThat(theme.isHttpOnly()).isTrue();
        assertThat(response.getHeader("Set-Cookie")).contains("SameSite=Lax");
    }

    @Test
    void pagesUseTheSavedTheme() throws Exception {
        String login = page(get("/login").cookie(new Cookie("theme", "dark")));

        assertThat(login).contains("data-bs-theme=\"dark\" data-theme-preference=\"dark\"", "bi-moon-stars");
    }

    @Test
    void theClassicDesignIsAlwaysLightAndHasNoThemeMenu() throws Exception {
        String login = page(get("/login").cookie(new Cookie("theme", "dark"), new Cookie("design", "classic")));

        assertThat(login)
                .contains("data-bs-theme=\"light\" data-theme-preference=\"light\"", "<body class=\"ui-classic\">")
                .doesNotContain("Change theme");
    }

    @Test
    void aLanguageChoiceChangesThePages() throws Exception {
        Cookie lang = save("lang", "hu", "returnTo", "/profile").andReturn().getResponse().getCookie("lang");
        assertThat(lang).isNotNull();
        assertThat(lang.getValue()).isEqualTo("hu");
        assertThat(lang.getMaxAge()).isEqualTo(365 * 24 * 60 * 60);

        String profile = page(get("/profile").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                .header("Accept-Language", "ro").cookie(lang));

        assertThat(profile).contains("<html lang=\"hu\"", "Megjelenés", "Új kinézet");
    }

    @Test
    void unknownValuesChangeNothing() throws Exception {
        MockHttpServletResponse response = save("theme", "purple", "lang", "de", "returnTo", "/login")
                .andExpect(redirectedUrl("/login"))
                .andReturn().getResponse();

        assertThat(response.getCookies()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"//evil.example", "https://evil.example/login", "/\\evil.example"})
    void theReturnPathMustBeOnThisSite(String returnTo) throws Exception {
        save("theme", "light", "returnTo", returnTo).andExpect(redirectedUrl("/"));
    }

    @Test
    void theReturnPathKeepsItsQueryAndBraces() throws Exception {
        save("theme", "light", "returnTo", "/entries?page=2").andExpect(redirectedUrl("/entries?page=2"));
        save("theme", "light", "returnTo", "/x{y}").andExpect(redirectedUrl("/x{y}"));
    }

    @Test
    void visitorsCanChooseOnTheLoginPageButNotWithoutTheFormToken() throws Exception {
        save("lang", "ro", "returnTo", "/login").andExpect(redirectedUrl("/login"));

        mvc.perform(post("/preferences").param("lang", "ro")).andExpect(status().isForbidden());
    }

    @Test
    void choicesWorkWhileTheUserStillHasToEnterTheTwoFactorCode() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setSecret(new GoogleAuthenticator().createCredentials().getKey());
        maria.setTwoFactorEnabled(true);
        users.save(maria);
        MockHttpSession session = (MockHttpSession) mvc.perform(formLogin("/login").user("maria").password(TestData.PASSWORD))
                .andReturn().getRequest().getSession(false);

        mvc.perform(post("/preferences").session(session).with(csrf()).param("lang", "ro").param("returnTo", "/2fa/enter-code"))
                .andExpect(redirectedUrl("/2fa/enter-code"));
    }

    @Test
    void theNewDesignSwitchTurnsTheClassicDesignOnAndOff() throws Exception {
        Cookie off = save("_newDesign", "on").andReturn().getResponse().getCookie("design");
        Cookie on = save("_newDesign", "on", "newDesign", "true").andReturn().getResponse().getCookie("design");
        Cookie notInForm = save("theme", "dark").andReturn().getResponse().getCookie("design");

        assertThat(off).isNotNull();
        assertThat(off.getValue()).isEqualTo("classic");
        assertThat(on).isNotNull();
        assertThat(on.getValue()).isEqualTo("clarity");
        assertThat(notInForm).isNull();
    }

    @Test
    void theProfileShowsTheCurrentChoices() throws Exception {
        String profile = page(get("/profile").with(loggedInAs(data.user("maria", Role.MODERATOR)))
                .cookie(new Cookie("theme", "light"), new Cookie("lang", "ro")));

        assertThat(profile)
                .containsPattern("id=\"theme-light\"[^>]*checked")
                .containsPattern("value=\"ro\"[^>]*selected")
                .containsPattern("id=\"display-new-design\"[^>]*checked")
                .contains("Afișare");
    }

    @Test
    void theMenusReturnToTheCurrentPage() throws Exception {
        String entries = page(get("/entries?page=0").with(loggedInAs(data.user("maria", Role.MODERATOR))));

        assertThat(entries).contains("name=\"returnTo\" value=\"/entries?page=0\"");
    }

    @Test
    void aPageShownAfterAPostReturnsToThePageThatSentTheForm() throws Exception {
        WebUser moderator = data.user("maria", Role.MODERATOR);

        // A form with errors comes back from POST /entries/add; the menus reload with GET
        String withReferer = mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf())
                        .header("Referer", "http://localhost/entries/add?from=home"))
                .andReturn().getResponse().getContentAsString();
        String withoutReferer = mvc.perform(post("/entries/add").with(loggedInAs(moderator)).with(csrf()))
                .andReturn().getResponse().getContentAsString();

        assertThat(withReferer).contains("is-invalid", "name=\"returnTo\" value=\"/entries/add?from=home\"");
        assertThat(withoutReferer).contains("is-invalid", "name=\"returnTo\" value=\"/home\"");
    }
}
