package net.rolibrt.itp_reminder.config;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may open which page (SecurityConfig and TrafficFilter). */
class AccessRulesIT extends IntegrationTest {

    @Autowired
    private WebUserRepository users;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/home", "/entries", "/entries/add", "/users", "/admin/settings", "/profile"})
    void anonymousVisitorsAreSentToTheLoginPage(String url) throws Exception {
        mvc.perform(get(url))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/login", "/css/style.css", "/js/ping.js", "/images/logo.png",
            "/error/account-locked", "/error/account-closed"})
    void publicPagesAndFilesNeedNoLogin(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/home", "/entries", "/entries/add", "/profile", "/ping"})
    void moderatorsCanOpenTheirPages(String url) throws Exception {
        WebUser moderator = data.user("maria", Role.MODERATOR);

        mvc.perform(get(url).with(loggedInAs(moderator))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users", "/users/add", "/admin/settings"})
    void moderatorsCannotOpenAdminPages(String url) throws Exception {
        WebUser moderator = data.user("maria", Role.MODERATOR);

        mvc.perform(get(url).with(loggedInAs(moderator))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/home", "/entries", "/entries/add", "/users", "/users/add", "/admin/settings", "/profile"})
    void adminsCanOpenEveryPage(String url) throws Exception {
        mvc.perform(get(url).with(loggedInAs(data.admin()))).andExpect(status().isOk());
    }

    @Test
    void aClosedAccountIsLoggedOutOnItsNextRequest() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setClosed(true);
        users.save(maria);

        mvc.perform(get("/home").with(loggedInAs(maria))).andExpect(redirectedUrl("/error/account-closed"));
    }
}
