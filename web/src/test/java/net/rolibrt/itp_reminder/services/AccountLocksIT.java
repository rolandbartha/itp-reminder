package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.Parallel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;

/** Password tries that arrive at the same time, the right password, and saves that must not undo a newer lock. */
class AccountLocksIT extends IntegrationTest {

    @Autowired
    private AccountLocks accountLocks;

    @Autowired
    private WebUserRepository users;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private WebUser reload(WebUser user) {
        return users.findById(user.getId()).orElseThrow();
    }

    /** The user maria, locked since {@code lockTime} (null: by an admin) with these counts. */
    private WebUser lockedBy(int wrongPasswords, int wrongCodes, Instant lockTime) {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setFailedLoginAttempts(wrongPasswords);
        maria.setFailed2FAAttempts(wrongCodes);
        maria.setLocked(true);
        maria.setLockTime(lockTime);
        return users.save(maria);
    }

    @Test
    void parallelLoginsGetTriesOnlyUpToTheLock() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        List<Boolean> tries = Parallel.run(2 * MAX_FAILED_TRIES, () -> accountLocks.reserveLoginTry("maria"));

        assertThat(tries).as("tries given").filteredOn(Boolean::booleanValue).hasSize(MAX_FAILED_TRIES);
        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).as("tries on the locked account are not counted")
                .isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void anExpiredLockOpensAndGivesATry() {
        WebUser maria = lockedBy(MAX_FAILED_TRIES, 0, Instant.now().minus(Duration.ofDays(1)));

        assertThat(accountLocks.reserveLoginTry("maria")).isTrue();

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isFalse();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void theRightPasswordOpensALockThatPasswordTriesSetAfterItsTry() {
        WebUser maria = data.user("maria", Role.MODERATOR);
        for (int attempt = 0; attempt < MAX_FAILED_TRIES; attempt++) {
            assertThat(accountLocks.reserveLoginTry("maria")).isTrue(); // the last one locks
        }

        assertThat(accountLocks.loginSucceeded("maria")).as("open").isTrue();

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isFalse();
        assertThat(after.getLockTime()).isNull();
        assertThat(after.getFailedLoginAttempts()).isZero();
    }

    @Test
    void theRightPasswordKeepsALockFromWrongCodes() {
        WebUser maria = lockedBy(1, MAX_FAILED_TRIES, Instant.now());

        assertThat(accountLocks.loginSucceeded("maria")).as("open").isFalse();

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void theRightPasswordKeepsAnAdminLock() {
        WebUser maria = lockedBy(1, 0, null);

        assertThat(accountLocks.loginSucceeded("maria")).as("open").isFalse();

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void anAdminLockReplacesALockFromWrongPasswords() {
        WebUser maria = lockedBy(MAX_FAILED_TRIES, 0, Instant.now().minus(Duration.ofDays(1)));

        accountLocks.setLockedByAdmin(maria.getId(), true);

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getLockTime()).as("an admin lock does not run out").isNull();
        assertThat(after.getFailedLoginAttempts()).isZero();
        assertThat(after.getFailed2FAAttempts()).isZero();
        assertThat(accountLocks.isLocked(maria.getId())).as("locked after the time of the old lock").isTrue();
        assertThat(accountLocks.reserveLoginTry("maria")).as("a try").isFalse();
        assertThat(accountLocks.loginSucceeded("maria")).as("open").isFalse();
    }

    @Test
    void anAdminUnlockOpensALockFromWrongCodes() {
        WebUser maria = lockedBy(1, MAX_FAILED_TRIES, Instant.now());

        accountLocks.setLockedByAdmin(maria.getId(), false);

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isFalse();
        assertThat(after.getLockTime()).isNull();
        assertThat(after.getFailedLoginAttempts()).isZero();
        assertThat(after.getFailed2FAAttempts()).isZero();
        assertThat(accountLocks.reserveLoginTry("maria")).as("a try").isTrue();
    }

    @Test
    void anAdminLockOfAUserThatIsGoneChangesNothing() {
        WebUser maria = data.user("maria", Role.MODERATOR);
        users.deleteById(maria.getId());

        accountLocks.setLockedByAdmin(maria.getId(), true);

        assertThat(users.findById(maria.getId())).isEmpty();
    }

    @Test
    void aSaveOfOtherColumnsDoesNotUndoANewerLock() {
        WebUser maria = data.user("maria", Role.MODERATOR);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        TransactionTemplate otherTransaction = new TransactionTemplate(transactionManager);
        otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transaction.executeWithoutResult(status -> {
            WebUser read = users.findById(maria.getId()).orElseThrow(); // not locked yet
            otherTransaction.executeWithoutResult(other -> {
                // Meanwhile wrong codes lock the account
                WebUser locked = users.findById(maria.getId()).orElseThrow();
                locked.setLocked(true);
                locked.setLockTime(Instant.now());
                locked.setFailed2FAAttempts(MAX_FAILED_TRIES);
            });
            read.setEmail("maria@example.org");
        });

        WebUser after = reload(maria);
        assertThat(after.getEmail()).isEqualTo("maria@example.org");
        assertThat(after.isLocked()).as("the save wrote only the email").isTrue();
        assertThat(after.getFailed2FAAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }
}
