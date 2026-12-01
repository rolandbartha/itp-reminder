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

import java.time.Instant;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;

/** Wrong passwords that arrive at the same time, and saves that must not undo a newer lock. */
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

    @Test
    void parallelWrongPasswordsAreAllCountedUpToTheLock() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        Parallel.run(2 * MAX_FAILED_TRIES, () -> {
            accountLocks.countFailedLogin("maria");
            return null;
        });

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).as("tries on the locked account are not counted")
                .isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void clearingTheWrongPasswordsKeepsTheLock() {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setFailedLoginAttempts(1);
        maria.setLocked(true);
        maria.setLockTime(Instant.now());
        users.save(maria);

        accountLocks.clearFailedLogins(maria.getId());

        WebUser after = reload(maria);
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailedLoginAttempts()).isEqualTo(1);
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
