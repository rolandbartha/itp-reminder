package net.rolibrt.itp_reminder.auth;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.Parallel;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login, failed attempts and account locks. */
class LoginIT extends IntegrationTest {

    private static final String WRONG_PASSWORD = "wrong-password";
    private static final String HOME = "/home";
    private static final String BAD_CREDENTIALS = "/login?error=bad_credentials";
    private static final String LOCKED = "/login?error=locked";

    /** The answer to one login of a burst. */
    private record Answer(boolean rightPassword, String redirect) {
    }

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

    private String redirectOfLogIn(String username, String password) throws Exception {
        return logIn(username, password).andReturn().getResponse().getRedirectedUrl();
    }

    private void awaitLock(String username) throws InterruptedException {
        Instant deadline = Instant.now().plusSeconds(30);
        while (!reload(username).isLocked()) {
            if (Instant.now().isAfter(deadline)) {
                fail("The account did not lock");
            }
            Thread.sleep(5);
        }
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
    void aBurstOfLoginsGetsNoMorePasswordsCheckedThanTheLimit() throws Exception {
        data.user("maria", Role.MODERATOR);
        AtomicInteger next = new AtomicInteger();

        List<Answer> answers = Parallel.run(30, () -> {
            if (next.getAndIncrement() == 0) {
                // The right password arrives when the wrong ones of the burst have taken all the tries
                awaitLock("maria");
                return new Answer(true, redirectOfLogIn("maria", TestData.PASSWORD));
            }
            return new Answer(false, redirectOfLogIn("maria", WRONG_PASSWORD));
        });

        assertThat(answers).extracting(Answer::redirect).doesNotContain(HOME).containsOnly(BAD_CREDENTIALS, LOCKED);
        assertThat(answers).filteredOn(Answer::rightPassword).extracting(Answer::redirect)
                .as("the right password after the limit gets the answer of any locked account")
                .containsExactly(LOCKED);
        assertThat(answers).filteredOn(answer -> BAD_CREDENTIALS.equals(answer.redirect()))
                .as("passwords checked").hasSizeLessThanOrEqualTo(MAX_FAILED_TRIES);
        WebUser maria = reload("maria");
        assertThat(maria.isLocked()).isTrue();
        assertThat(maria.getFailedLoginAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void wrongPasswordsBetweenThePageViewsOfTheUserStillLockTheAccount() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        for (int attempt = 0; attempt < MAX_FAILED_TRIES; attempt++) {
            // The user works in her session, and somebody else tries passwords
            mvc.perform(get(HOME).with(loggedInAs(maria))).andExpect(status().isOk());
            logIn("maria", WRONG_PASSWORD);
        }

        WebUser after = reload("maria");
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(MAX_FAILED_TRIES);
        mvc.perform(get(HOME).with(loggedInAs(maria))).andExpect(redirectedUrl("/error/account-locked"));
    }

    @Test
    void theRightPasswordOnTheLastTryLogsInAndClearsTheCount() throws Exception {
        data.user("maria", Role.MODERATOR);
        for (int attempt = 1; attempt < MAX_FAILED_TRIES; attempt++) {
            logIn("maria", WRONG_PASSWORD);
        }

        logIn("maria", TestData.PASSWORD)
                .andExpect(authenticated().withUsername("maria"))
                .andExpect(redirectedUrl(HOME));

        WebUser maria = reload("maria");
        assertThat(maria.isLocked()).isFalse();
        assertThat(maria.getLockTime()).isNull();
        assertThat(maria.getFailedLoginAttempts()).isZero();
        // The wrong passwords after the login get all the tries again
        for (int attempt = 1; attempt < MAX_FAILED_TRIES; attempt++) {
            logIn("maria", WRONG_PASSWORD).andExpect(redirectedUrl(BAD_CREDENTIALS));
        }
        assertThat(reload("maria").isLocked()).isFalse();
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
