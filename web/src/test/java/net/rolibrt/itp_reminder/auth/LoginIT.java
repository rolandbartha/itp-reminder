package net.rolibrt.itp_reminder.auth;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** Login, failed attempts and account locks. */
class LoginIT extends IntegrationTest {

    private static final String WRONG_PASSWORD = "wrong-password";

    @Autowired
    private WebUserRepository users;

    @Autowired
    private SettingsRepository settings;

    private ResultActions logIn(String username, String password) throws Exception {
        return mvc.perform(formLogin("/login").user(username).password(password));
    }

    private void failFiveTimes(String username) throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            logIn(username, WRONG_PASSWORD);
        }
    }

    private WebUser reload(String username) {
        return users.findByUsername(username).orElseThrow();
    }

    private void moveLockTimeBack(String username, Duration duration) {
        WebUser user = reload(username);
        user.setLockTime(Instant.now().minus(duration));
        users.save(user);
    }

    @Test
    void theRightPasswordLogsInAndOpensHome() throws Exception {
        logIn(TestData.ADMIN, TestData.ADMIN_PASSWORD)
                .andExpect(authenticated().withUsername(TestData.ADMIN))
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void aWrongPasswordShowsTheGeneralErrorAndIsCounted() throws Exception {
        data.user("maria", Role.MODERATOR);

        logIn("maria", WRONG_PASSWORD)
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error=bad_credentials"));
        assertThat(reload("maria").getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void anUnknownUsernameShowsTheSameErrorAsAWrongPassword() throws Exception {
        logIn("nobody", WRONG_PASSWORD).andExpect(redirectedUrl("/login?error=bad_credentials"));
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() throws Exception {
        data.user("maria", Role.MODERATOR);

        failFiveTimes("maria");

        WebUser maria = reload("maria");
        assertThat(maria.isLocked()).isTrue();
        assertThat(maria.getLockTime()).isNotNull();
        logIn("maria", TestData.PASSWORD).andExpect(redirectedUrl("/login?error=locked"));
    }

    @Test
    void theLoginErrorsDoNotTellTheLockTimeOrTheAttemptsLeft() throws Exception {
        for (String error : new String[]{"bad_credentials", "locked", "closed"}) {
            String page = mvc.perform(get("/login").param("error", error))
                    .andReturn().getResponse().getContentAsString();

            assertThat(page).as(error)
                    .doesNotContainPattern("(?i)\\d+\\s*minutes?")
                    .doesNotContainPattern("(?i)\\d+\\s*(tries|attempts)\\s*left");
        }
    }

    @Test
    void attemptsOnALockedAccountDoNotMoveTheLockTime() throws Exception {
        data.user("maria", Role.MODERATOR);
        failFiveTimes("maria");
        Instant lockedAt = reload("maria").getLockTime();

        logIn("maria", WRONG_PASSWORD);
        logIn("maria", TestData.PASSWORD);

        WebUser maria = reload("maria");
        assertThat(maria.getLockTime()).isEqualTo(lockedAt);
        assertThat(maria.getFailedLoginAttempts()).isEqualTo(5);
    }

    @Test
    void theLockEndsAfterTheConfiguredTime() throws Exception {
        data.user("maria", Role.MODERATOR);
        failFiveTimes("maria");
        moveLockTimeBack("maria", Duration.ofMinutes(20));

        logIn("maria", TestData.PASSWORD).andExpect(redirectedUrl("/home"));

        WebUser maria = reload("maria");
        assertThat(maria.isLocked()).isFalse();
        assertThat(maria.getFailedLoginAttempts()).isZero();
    }

    @Test
    void aLongerConfiguredLockKeepsTheAccountLocked() throws Exception {
        settings.save(new Setting("account_lock_minutes", "30"));
        data.user("maria", Role.MODERATOR);
        failFiveTimes("maria");
        moveLockTimeBack("maria", Duration.ofMinutes(20));

        logIn("maria", TestData.PASSWORD).andExpect(redirectedUrl("/login?error=locked"));
    }

    @Test
    void aClosedAccountCannotLogIn() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setClosed(true);
        users.save(maria);

        logIn("maria", TestData.PASSWORD).andExpect(redirectedUrl("/login?error=closed"));
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        mvc.perform(logout()).andExpect(redirectedUrl("/login?logout"));
    }
}
