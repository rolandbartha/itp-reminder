package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.services.AccountLocks;
import net.rolibrt.itp_reminder.support.HoldablePasswordEncoder;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

    @Autowired
    private AccountLocks accountLocks;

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

    private static final String NEW_PASSWORD = "N3wPassword";

    /** Password tries (each one counts as wrong until the right password clears it). */
    private void loginTries(String username, int tries) {
        for (int attempt = 0; attempt < tries; attempt++) {
            assertThat(accountLocks.reserveLoginTry(username)).as("a try").isTrue();
        }
    }

    /**
     * The edit form of the user with a new password. {@code wasLocked} is the Locked switch as the form showed
     * it, {@code locked} the switch as the admin sends it.
     */
    private MockHttpServletRequestBuilder editWithNewPassword(WebUser user, boolean wasLocked, boolean locked) {
        MockHttpServletRequestBuilder form = post("/users/edit/" + user.getId()).with(loggedInAs(data.admin())).with(csrf())
                .param("username", user.getUsername())
                .param("email", user.getEmail())
                .param("password", NEW_PASSWORD)
                .param("roles", "MODERATOR")
                .param("wasLocked", String.valueOf(wasLocked));
        return locked ? form.param("locked", "true") : form; // an unchecked box sends nothing
    }

    /**
     * Sends the form in another thread and stops the request while it encodes the new password: the request
     * read the user, but did not save yet. Then {@code meanwhile} runs (and commits), and the request goes on.
     */
    private void saveWhile(MockHttpServletRequestBuilder form, Runnable meanwhile) throws Exception {
        ExecutorService adminThread = Executors.newSingleThreadExecutor();
        try (HoldablePasswordEncoder.Hold hold = ((HoldablePasswordEncoder) passwordEncoder).hold(NEW_PASSWORD)) {
            Future<ResultActions> save = adminThread.submit(() -> mvc.perform(form));
            hold.awaitReached();
            meanwhile.run();
            hold.release();
            save.get(60, TimeUnit.SECONDS).andExpect(redirectedUrl("/users"));
        } finally {
            adminThread.shutdownNow();
        }
    }

    /** The account has an admin lock: it has no lockTime, so it does not run out, and the right password does not open it. */
    private void assertAdminLock(WebUser user) {
        WebUser after = users.findById(user.getId()).orElseThrow();
        assertThat(after.isLocked()).as("locked").isTrue();
        assertThat(after.getLockTime()).as("an admin lock does not run out").isNull();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, after.getPassword())).as("the new password").isTrue();
        assertThat(accountLocks.loginSucceeded(user.getUsername())).as("the right password opens the lock").isFalse();
        assertThat(accountLocks.isLocked(user.getId())).as("locked after the right password").isTrue();
    }

    @Test
    void anAdminLockStaysAnAdminLockWhenWrongPasswordsLockDuringTheSave() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        loginTries("ion", MAX_FAILED_TRIES - 1);

        // The admin locks the account. Meanwhile the last wrong password locks it for a time.
        saveWhile(editWithNewPassword(ion, false, true), () -> loginTries("ion", 1));

        assertAdminLock(ion);
    }

    @Test
    void anAdminLockStaysWhenTheRightPasswordOpensDuringTheSave() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        loginTries("ion", MAX_FAILED_TRIES); // the last try locks, and its password check is still running

        // The admin's form showed the account open, and the admin locks it. Meanwhile the password of the last
        // try is right, and it opens the lock that the tries set.
        saveWhile(editWithNewPassword(ion, false, true),
                () -> assertThat(accountLocks.loginSucceeded("ion")).as("open").isTrue());

        assertAdminLock(ion);
    }

    @Test
    void anAdminUnlockOpensALockThatWrongPasswordsSetDuringTheSave() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        loginTries("ion", MAX_FAILED_TRIES - 1);

        // The admin's form showed the account locked (the lock opened since), and the admin unlocks it.
        // Meanwhile the last wrong password locks it again.
        saveWhile(editWithNewPassword(ion, true, false), () -> loginTries("ion", 1));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(after.isLocked()).as("locked").isFalse();
        assertThat(after.getLockTime()).isNull();
        assertThat(after.getFailedLoginAttempts()).isZero();
        assertThat(after.getFailed2FAAttempts()).isZero();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, after.getPassword())).as("the new password").isTrue();
        assertThat(accountLocks.isLocked(ion.getId())).as("locked").isFalse();
    }

    @Test
    void aSaveThatKeepsTheSwitchKeepsALockSetDuringTheSave() throws Exception {
        WebUser ion = data.user("ion", Role.MODERATOR);
        loginTries("ion", MAX_FAILED_TRIES - 1);

        // The admin changes only the password. Meanwhile the last wrong password locks the account.
        saveWhile(editWithNewPassword(ion, false, false), () -> loginTries("ion", 1));

        WebUser after = users.findById(ion.getId()).orElseThrow();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, after.getPassword())).as("the new password").isTrue();
        assertThat(after.isLocked()).as("the save wrote no lock columns").isTrue();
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
