package net.rolibrt.itp_reminder.auth;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.TrustedDeviceRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two-step login with an authenticator app, and trusted devices. */
class TwoFactorIT extends IntegrationTest {

    private static final GoogleAuthenticator AUTHENTICATOR_APP = new GoogleAuthenticator();
    /** Browsers always send a User-Agent; the trusted device stores the browser and system from it. */
    private static final String BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    @Autowired
    private WebUserRepository users;

    @Autowired
    private TrustedDeviceRepository devices;

    private WebUser userWithTwoFactor() {
        WebUser user = data.user("maria", Role.MODERATOR);
        user.setSecret(AUTHENTICATOR_APP.createCredentials().getKey());
        user.setTwoFactorEnabled(true);
        return users.save(user);
    }

    /** The code the app shows now ({@code step} 0) or in a later 30-second step. */
    private static String code(String secret, int step) {
        int code = AUTHENTICATOR_APP.getTotpPassword(secret, System.currentTimeMillis() + step * 30_000L);
        return String.format("%06d", code);
    }

    /** A code that is valid in no 30-second step the server accepts. */
    private static String wrongCode(String secret) {
        return String.format("%06d", (Integer.parseInt(code(secret, 0)) + 500_000) % 1_000_000);
    }

    private MockHttpSession logIn(WebUser user) throws Exception {
        MvcResult result = mvc.perform(formLogin("/login").user(user.getUsername()).password(TestData.PASSWORD))
                .andExpect(authenticated())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private ResultActions enterCode(MockHttpSession session, String code, boolean trustDevice) throws Exception {
        return mvc.perform(post("/2fa/enter-code").session(session).with(csrf())
                .header("User-Agent", BROWSER)
                .param("code", code)
                .param("trustDevice", String.valueOf(trustDevice)));
    }

    private ResultActions enable(MockHttpSession session, String code) throws Exception {
        return mvc.perform(post("/2fa/enable").session(session).with(csrf()).param("code", code));
    }

    private ResultActions disable(MockHttpSession session, String code) throws Exception {
        return mvc.perform(post("/2fa/disable").session(session).with(csrf()).param("code", code));
    }

    /** Logs in a user without 2FA and opens the profile page, which makes the secret for the app. */
    private MockHttpSession logInToTurnOnTwoFactor(WebUser user) throws Exception {
        MockHttpSession session = logIn(user);
        mvc.perform(get("/profile").session(session)).andExpect(status().isOk());
        return session;
    }

    private WebUser reload(WebUser user) {
        return users.findById(user.getId()).orElseThrow();
    }

    /** Locks the account as wrong codes or passwords do, while the user is logged in. */
    private void lock(WebUser user) {
        WebUser locked = reload(user);
        locked.setLocked(true);
        locked.setLockTime(Instant.now());
        users.save(locked);
    }

    /** Closes the account, while the user is logged in. */
    private void close(WebUser user) {
        WebUser closed = reload(user);
        closed.setClosed(true);
        users.save(closed);
    }

    @Test
    void afterThePasswordTheAppAsksForTheCode() throws Exception {
        MockHttpSession session = logIn(userWithTwoFactor());

        mvc.perform(get("/home").session(session)).andExpect(redirectedUrl("/2fa/enter-code"));
    }

    @Test
    void aValidCodeOpensTheApp() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);

        enterCode(session, code(maria.getSecret(), 0), false).andExpect(redirectedUrl("/home"));

        mvc.perform(get("/home").session(session)).andExpect(status().isOk());
    }

    @Test
    void aCodeCannotBeUsedTwice() throws Exception {
        WebUser maria = userWithTwoFactor();
        String code = code(maria.getSecret(), 0);
        enterCode(logIn(maria), code, false).andExpect(redirectedUrl("/home"));

        enterCode(logIn(maria), code, false).andExpect(redirectedUrl("/2fa/enter-code"));
    }

    @Test
    void fiveWrongCodesLockTheAccountAndEndTheSession() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);

        for (int attempt = 0; attempt < 4; attempt++) {
            enterCode(session, wrongCode(maria.getSecret()), false).andExpect(redirectedUrl("/2fa/enter-code"));
        }
        enterCode(session, wrongCode(maria.getSecret()), false).andExpect(redirectedUrl("/error/account-locked"));

        assertThat(reload(maria).isLocked()).isTrue();
        assertThat(session.isInvalid()).as("no more tries in this session").isTrue();
    }

    @Test
    void aLockedAccountGetsNoCodeCheckedNotEvenAValidOne() throws Exception {
        // Guessing must stop at the lock: a session that passed the password step could go on trying
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        lock(maria);

        Cookie trustedDevice = enterCode(session, code(maria.getSecret(), 0), true)
                .andExpect(redirectedUrl("/error/account-locked"))
                .andReturn().getResponse().getCookie("trusted_device");

        assertThat(trustedDevice).as("no trusted device for a guessed code").isNull();
        assertThat(devices.findAllByUserId(maria.getId())).isEmpty();
        assertThat(session.isInvalid()).isTrue();
        assertThat(reload(maria).isLocked()).isTrue();
    }

    @Test
    void aLockWhoseTimeIsOverLetsAValidCodeIn() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        WebUser locked = reload(maria);
        locked.setLocked(true);
        locked.setLockTime(Instant.now().minus(Duration.ofDays(1)));
        users.save(locked);

        enterCode(session, code(maria.getSecret(), 0), false).andExpect(redirectedUrl("/home"));

        assertThat(reload(maria).isLocked()).isFalse();
    }

    @Test
    void fiveWrongCodesWhenTurningOffTwoFactorEndTheSession() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        enterCode(session, code(maria.getSecret(), 0), false).andExpect(redirectedUrl("/home"));

        for (int attempt = 0; attempt < 4; attempt++) {
            disable(session, wrongCode(maria.getSecret())).andExpect(redirectedUrl("/profile"));
        }
        disable(session, wrongCode(maria.getSecret())).andExpect(redirectedUrl("/error/account-locked"));

        assertThat(session.isInvalid()).isTrue();
        assertThat(reload(maria).isTwoFactorEnabled()).as("still on").isTrue();
    }

    @Test
    void fiveWrongCodesWhenTurningOnTwoFactorEndTheSession() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        MockHttpSession session = logInToTurnOnTwoFactor(maria);
        String secret = reload(maria).getSecret();

        for (int attempt = 0; attempt < 4; attempt++) {
            enable(session, wrongCode(secret)).andExpect(redirectedUrl("/profile"));
        }
        enable(session, wrongCode(secret)).andExpect(redirectedUrl("/error/account-locked"));

        assertThat(session.isInvalid()).isTrue();
        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.isTwoFactorEnabled()).as("still off").isFalse();
    }

    @Test
    void aLockedAccountCannotTurnOnTwoFactorNotEvenWithAValidCode() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        MockHttpSession session = logInToTurnOnTwoFactor(maria);
        String secret = reload(maria).getSecret();
        lock(maria);

        enable(session, code(secret, 0)).andExpect(redirectedUrl("/error/account-locked"));

        assertThat(session.isInvalid()).isTrue();
        WebUser after = reload(maria);
        assertThat(after.isTwoFactorEnabled()).as("still off").isFalse();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailed2FAAttempts()).as("no code checked").isZero();
    }

    @Test
    void aLockedAccountCannotTurnOffTwoFactorNotEvenWithAValidCode() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        enterCode(session, code(maria.getSecret(), 0), true).andExpect(redirectedUrl("/home"));
        lock(maria);

        disable(session, code(maria.getSecret(), 1)).andExpect(redirectedUrl("/error/account-locked"));

        assertThat(session.isInvalid()).isTrue();
        WebUser after = reload(maria);
        assertThat(after.isTwoFactorEnabled()).as("still on").isTrue();
        assertThat(after.getSecret()).isEqualTo(maria.getSecret());
        assertThat(devices.findAllByUserId(maria.getId())).as("the trusted device stays").hasSize(1);
    }

    @Test
    void aClosedAccountGetsNoCodeChecked() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        close(maria);

        Cookie trustedDevice = enterCode(session, code(maria.getSecret(), 0), true)
                .andExpect(redirectedUrl("/error/account-closed"))
                .andReturn().getResponse().getCookie("trusted_device");

        assertThat(trustedDevice).isNull();
        assertThat(devices.findAllByUserId(maria.getId())).isEmpty();
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void aClosedAccountCannotTurnOnTwoFactor() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        MockHttpSession session = logInToTurnOnTwoFactor(maria);
        String secret = reload(maria).getSecret();
        close(maria);

        enable(session, code(secret, 0)).andExpect(redirectedUrl("/error/account-closed"));

        assertThat(session.isInvalid()).isTrue();
        assertThat(reload(maria).isTwoFactorEnabled()).as("still off").isFalse();
    }

    @Test
    void aClosedAccountCannotTurnOffTwoFactor() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        enterCode(session, code(maria.getSecret(), 0), false).andExpect(redirectedUrl("/home"));
        close(maria);

        disable(session, code(maria.getSecret(), 1)).andExpect(redirectedUrl("/error/account-closed"));

        assertThat(session.isInvalid()).isTrue();
        assertThat(reload(maria).isTwoFactorEnabled()).as("still on").isTrue();
    }

    @Test
    void aTrustedDeviceSkipsTheCodeNextTime() throws Exception {
        WebUser maria = userWithTwoFactor();
        Cookie trustedDevice = enterCode(logIn(maria), code(maria.getSecret(), 0), true)
                .andReturn().getResponse().getCookie("trusted_device");

        assertThat(trustedDevice).isNotNull();
        assertThat(devices.findAllByUserId(maria.getId())).hasSize(1);
        mvc.perform(get("/home").session(logIn(maria)).cookie(trustedDevice)).andExpect(status().isOk());
    }

    @Test
    void turningOffTwoFactorAlsoRemovesTheTrustedDevices() throws Exception {
        WebUser maria = userWithTwoFactor();
        MockHttpSession session = logIn(maria);
        enterCode(session, code(maria.getSecret(), 0), true);

        mvc.perform(post("/2fa/disable").session(session).with(csrf()).param("code", code(maria.getSecret(), 1)))
                .andExpect(redirectedUrl("/profile"));

        assertThat(reload(maria).isTwoFactorEnabled()).isFalse();
        assertThat(devices.findAllByUserId(maria.getId())).isEmpty();
    }

    @Test
    void turningOnTwoFactorNeedsAValidCode() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        mvc.perform(get("/profile").with(loggedInAs(maria))).andExpect(status().isOk());
        String secret = reload(maria).getSecret();

        mvc.perform(post("/2fa/enable").with(loggedInAs(maria)).with(csrf()).param("code", wrongCode(secret)))
                .andExpect(redirectedUrl("/profile"));
        assertThat(reload(maria).isTwoFactorEnabled()).isFalse();

        mvc.perform(post("/2fa/enable").with(loggedInAs(maria)).with(csrf()).param("code", code(secret, 0)))
                .andExpect(redirectedUrl("/profile"));
        assertThat(reload(maria).isTwoFactorEnabled()).isTrue();
    }
}
