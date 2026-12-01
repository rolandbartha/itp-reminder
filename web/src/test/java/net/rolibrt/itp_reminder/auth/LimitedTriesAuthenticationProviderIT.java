package net.rolibrt.itp_reminder.auth;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.services.AccountLocks;
import net.rolibrt.itp_reminder.services.WebUserDetailsService;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** A lock that comes while the password of a login is being checked. */
class LimitedTriesAuthenticationProviderIT extends IntegrationTest {

    @Autowired
    private WebUserDetailsService userDetailsService;

    @Autowired
    private AccountLocks accountLocks;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private WebUserRepository users;

    private final ExecutorService loginThread = Executors.newSingleThreadExecutor();
    /** Opens when the password check starts. */
    private final CountDownLatch checking = new CountDownLatch(1);
    /** The password check waits until this opens. */
    private final CountDownLatch release = new CountDownLatch(1);

    @AfterEach
    void stopLoginThread() {
        release.countDown();
        loginThread.shutdownNow();
    }

    /** The login provider of the application, with a password check that waits for {@link #release}. */
    private LimitedTriesAuthenticationProvider providerWithHeldPasswordCheck() {
        PasswordEncoder held = new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return passwordEncoder.encode(rawPassword);
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                checking.countDown();
                try {
                    if (!release.await(30, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The test did not release the password check");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return passwordEncoder.matches(rawPassword, encodedPassword);
            }
        };
        LimitedTriesAuthenticationProvider provider = new LimitedTriesAuthenticationProvider(userDetailsService, accountLocks);
        provider.setPasswordEncoder(held);
        return provider;
    }

    /** Starts a login with the right password and returns when its password check has started. */
    private Future<Authentication> startLoginWithTheRightPassword() throws InterruptedException {
        LimitedTriesAuthenticationProvider provider = providerWithHeldPasswordCheck();
        Future<Authentication> login = loginThread.submit(() -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("maria", TestData.PASSWORD)));
        assertThat(checking.await(30, TimeUnit.SECONDS)).as("the password check started").isTrue();
        return login;
    }

    private static void assertRefusedAsLocked(Future<Authentication> login) {
        assertThatThrownBy(() -> login.get(30, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(LockedException.class);
    }

    @Test
    void anAdminLockDuringThePasswordCheckRefusesTheRightPassword() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        Future<Authentication> login = startLoginWithTheRightPassword();

        // Meanwhile an admin locks the account
        mvc.perform(post("/users/edit/" + maria.getId()).with(loggedInAs(data.admin())).with(csrf())
                        .param("username", "maria")
                        .param("email", "maria@example.test")
                        .param("roles", "MODERATOR")
                        .param("locked", "true")
                        .param("wasLocked", "false"))
                .andExpect(redirectedUrl("/users"));
        release.countDown();

        assertRefusedAsLocked(login);
        WebUser after = users.findById(maria.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getLockTime()).as("still an admin lock").isNull();
    }

    @Test
    void aLockByWrongCodesDuringThePasswordCheckRefusesTheRightPassword() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        Future<Authentication> login = startLoginWithTheRightPassword();

        // Meanwhile wrong 2FA codes (in a session from before) lock the account
        WebUser locked = users.findById(maria.getId()).orElseThrow();
        locked.setFailed2FAAttempts(MAX_FAILED_TRIES);
        locked.setLocked(true);
        locked.setLockTime(Instant.now());
        users.save(locked);
        release.countDown();

        assertRefusedAsLocked(login);
        WebUser after = users.findById(maria.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailed2FAAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void withoutALockTheRightPasswordLogsIn() throws Exception {
        data.user("maria", Role.MODERATOR);
        Future<Authentication> login = startLoginWithTheRightPassword();
        release.countDown();

        assertThat(login.get(30, TimeUnit.SECONDS).isAuthenticated()).isTrue();
        assertThat(users.findByUsername("maria").orElseThrow().getFailedLoginAttempts()).isZero();
    }
}
