package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Managing users (admins only). */
class UsersIT extends IntegrationTest {

    @Autowired
    private WebUserRepository users;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    private ResultActions addUser(String username, String email, String password) throws Exception {
        return mvc.perform(post("/users/add").with(loggedInAs(data.admin())).with(csrf())
                .param("username", username)
                .param("email", email)
                .param("password", password)
                .param("roles", "MODERATOR"));
    }

    @Test
    void anAdminAddsAUser() throws Exception {
        addUser("ion", "ion@example.test", "Passw0rd1").andExpect(redirectedUrl("/users"));

        WebUser ion = users.findByUsername("ion").orElseThrow();
        assertThat(ion.getRoles()).containsExactly(Role.MODERATOR);
        assertThat(passwordEncoder.matches("Passw0rd1", ion.getPassword())).isTrue();
    }

    @Test
    void weakPasswordsAreRefused() throws Exception {
        addUser("ion", "ion@example.test", "short")
                .andExpect(view().name("users/add"))
                .andExpect(model().attributeHasFieldErrors("user", "password"));
        assertThat(users.findByUsername("ion")).isEmpty();
    }

    @Test
    void usernamesAndEmailsMustBeUnique() throws Exception {
        data.user("ion", Role.MODERATOR);

        addUser("ion", "other@example.test", "Passw0rd1")
                .andExpect(model().attributeHasFieldErrors("user", "username"));
        addUser("vlad", "ion@example.test", "Passw0rd1")
                .andExpect(model().attributeHasFieldErrors("user", "email"));
    }

    @Test
    void theEmailErrorIsShownWhenEditingAUser() throws Exception {
        data.user("maria", Role.MODERATOR);
        WebUser ion = data.user("ion", Role.MODERATOR);

        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "maria@example.test")
                        .param("roles", "MODERATOR"))
                .andExpect(view().name("users/edit"))
                .andExpect(model().attributeHasFieldErrors("user", "email"))
                .andExpect(content().string(containsString("Email already taken!")))
                // The form posts to the same user again after the error
                .andExpect(content().string(containsString("action=\"/users/edit/" + ion.getId() + "\"")));
    }

    private void lockByWrongPasswords(WebUser user) {
        WebUser locked = users.findById(user.getId()).orElseThrow();
        locked.setLocked(true);
        locked.setLockTime(Instant.now());
        locked.setFailedLoginAttempts(MAX_FAILED_TRIES);
        users.save(locked);
    }

    @Test
    void unlockingAUserResetsTheFailedAttempts() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        ion.setLocked(true);
        ion.setLockTime(Instant.now());
        ion.setFailedLoginAttempts(5);
        ion.setFailed2FAAttempts(2);
        users.save(ion);

        // The form showed the Locked switch on, and the admin switched it off (an unchecked box sends nothing)
        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "ion@example.test")
                        .param("roles", "MODERATOR")
                        .param("wasLocked", "true"))
                .andExpect(redirectedUrl("/users"));

        WebUser unlocked = users.findById(ion.getId()).orElseThrow();
        assertThat(unlocked.isLocked()).isFalse();
        assertThat(unlocked.getLockTime()).isNull();
        assertThat(unlocked.getFailedLoginAttempts()).isZero();
        assertThat(unlocked.getFailed2FAAttempts()).isZero();
    }

    @Test
    void aSaveWithAnOldUnlockedSwitchKeepsANewerLock() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        // The admin opens the form while the account is not locked
        String form = mvc.perform(get("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())))
                .andReturn().getResponse().getContentAsString();
        assertThat(form).containsPattern("<input[^>]*type=\"hidden\"[^>]*name=\"wasLocked\"[^>]*value=\"false\"");
        // Then wrong passwords lock the account
        lockByWrongPasswords(ion);

        // The admin changes only the email: the Locked switch is still off, as the form showed it
        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "ion@example.org")
                        .param("roles", "MODERATOR")
                        .param("wasLocked", "false"))
                .andExpect(redirectedUrl("/users"));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(after.getEmail()).isEqualTo("ion@example.org");
        assertThat(after.isLocked()).as("the admin did not touch the switch").isTrue();
        assertThat(after.getLockTime()).isNotNull();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void anAdminWhoSwitchesTheLockOnLocksUntilAnAdminUnlocks() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        lockByWrongPasswords(ion); // while the admin's form still shows the switch off

        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "ion@example.test")
                        .param("roles", "MODERATOR")
                        .param("locked", "true")
                        .param("wasLocked", "false"))
                .andExpect(redirectedUrl("/users"));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getLockTime()).as("an admin lock does not run out").isNull();
    }

    @Test
    void aFormWithoutTheShownSwitchStillLocks() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);

        // An edit page from before the hidden field: the lock must not get lost
        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "ion@example.test")
                        .param("roles", "MODERATOR")
                        .param("locked", "true"))
                .andExpect(redirectedUrl("/users"));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getLockTime()).as("an admin lock").isNull();
    }

    @Test
    void aFormWithoutTheShownSwitchDoesNotUnlock() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        lockByWrongPasswords(ion);

        mvc.perform(post("/users/edit/" + ion.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "ion")
                        .param("email", "ion@example.test")
                        .param("roles", "MODERATOR"))
                .andExpect(redirectedUrl("/users"));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getLockTime()).isNotNull();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void aPageAfterTheEndShowsTheLastPageInBothDesigns() throws Exception {
        data.user("maria", Role.MODERATOR);
        data.user("zoltan", Role.MODERATOR);

        String clarity = mvc.perform(get("/users/search").with(loggedInAs(data.admin()))
                        .param("size", "1").param("page", "999").param("sortBy", "username").param("direction", "asc"))
                .andReturn().getResponse().getContentAsString();
        String classic = mvc.perform(get("/users/search").with(loggedInAs(data.admin())).cookie(new Cookie("design", "classic"))
                        .param("size", "1").param("page", "999").param("sortBy", "username").param("direction", "asc"))
                .andReturn().getResponse().getContentAsString();

        assertThat(clarity).contains("3–3 of 3", "3 / 3", "zoltan").doesNotContain("999 / 3");
        assertThat(classic).contains("Page 3 of 3, Total users: 3", "zoltan");
    }

    @Test
    void theLockedColumnSortsByLockedState() throws Exception {
        mvc.perform(get("/users").with(loggedInAs(data.admin())))
                .andExpect(content().string(containsString("sortBy=locked")));
    }
}
