package net.rolibrt.itp_reminder.services;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * The account lock and the counts of wrong passwords and 2FA codes that cause it. Each change reads the
 * user's row again under a row lock (SELECT ... FOR UPDATE) and keeps the lock to the end of its
 * transaction. Parallel requests for one account thus take turns: each one sees the count and the lock
 * that the one before it saved, and none writes an old value back.
 */
@Service
public class AccountLocks {
    private static final Logger logger = LoggerFactory.getLogger(AccountLocks.class);

    /** Wrong passwords, or wrong 2FA codes, in a row that lock the account. Never shown to users. */
    public static final int MAX_FAILED_TRIES = 5;

    @PersistenceContext
    private EntityManager entityManager;
    private final WebUserRepository userRepository;
    private final SettingsService settingsService;

    public AccountLocks(WebUserRepository userRepository, SettingsService settingsService) {
        this.userRepository = userRepository;
        this.settingsService = settingsService;
    }

    /**
     * The user, read again from the database and locked until the transaction ends. Other transactions
     * that lock the same user wait until then.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<WebUser> lockRow(long userId) {
        WebUser user = entityManager.find(WebUser.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) {
            return Optional.empty();
        }
        // find() gives the copy that this request read before (open-in-view) as it was then: read it again
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(user);
    }

    /**
     * Whether a user from {@link #lockRow} is locked now. An automatic lock whose time is over is opened,
     * and the commit saves that.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean isLockedNow(WebUser user) {
        return user.isLocked() && user.isAccountLocked(settingsService.getAccountLockDuration());
    }

    /** Whether the account is locked now. An automatic lock whose time is over is opened and saved. */
    @Transactional
    public boolean isLocked(long userId) {
        return lockRow(userId).map(this::isLockedNow).orElse(false);
    }

    /**
     * Takes one password try before the password is checked. The try counts as wrong until
     * {@link #loginSucceeded} clears it, and the try that reaches the limit locks the account at once. Parallel
     * logins thus take turns at the row lock: no more passwords are checked than the limit allows, and a
     * request that comes after the limit gets no password check at all.
     *
     * @return false when the account is locked now (an automatic lock whose time is over is opened first), or
     * when the user is gone. The caller must then refuse the login and not check the password.
     */
    @Transactional
    public boolean reserveLoginTry(String username) {
        return userRepository.findByUsername(username).flatMap(user -> lockRow(user.getId())).map(user -> {
            if (isLockedNow(user)) {
                return false; // tries on a locked account must not move lockTime forward, or the lock never runs out
            }
            int tries = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(tries);
            if (tries >= MAX_FAILED_TRIES) {
                user.setLocked(true);
                user.setLockTime(Instant.now());
                logger.warn("Locked {}'s account due to too many failed login attempts!", user.getUsername());
            }
            return true;
        }).orElse(false);
    }

    /**
     * After the right password: the tries before it do not count any more. The try of this login was taken
     * while the account was not locked (see {@link #reserveLoginTry}), so a lock that password tries set since
     * then (this try or a parallel one) is opened too. A lock from wrong 2FA codes, or from an admin (no
     * lockTime), that came during the password check stays, and the account keeps its count.
     *
     * @return whether the account is open now. When it is not (or the user is gone), the caller must refuse
     * the login as locked.
     */
    @Transactional
    public boolean loginSucceeded(String username) {
        return userRepository.findByUsername(username).flatMap(user -> lockRow(user.getId())).map(user -> {
            if (user.isLocked()) {
                boolean lockedByPasswords = user.getLockTime() != null
                        && user.getFailed2FAAttempts() < MAX_FAILED_TRIES;
                if (!lockedByPasswords) {
                    return false;
                }
                user.setLocked(false);
                user.setLockTime(null);
                logger.info("Unlocked {}'s account: the right password came in a try before the lock", user.getUsername());
            }
            user.setFailedLoginAttempts(0);
            return true;
        }).orElse(false);
    }

    /**
     * An admin locks or unlocks the account. The change starts from the row as it is under the row lock, not
     * from the copy that the admin's request read before: a password try or a 2FA code that changed the lock
     * or a count since then comes before this change, and the admin's change wins. An admin lock has no
     * lockTime, so it does not run out, and the right password does not open it ({@link #loginSucceeded}).
     * Both changes set the counts of wrong passwords and wrong codes back to 0.
     * <p>
     * The user that the request read (open-in-view) is read again here, and changes to it that are not saved
     * get lost: save the other columns first.
     */
    @Transactional
    public void setLockedByAdmin(long userId, boolean locked) {
        lockRow(userId).ifPresent(user -> {
            user.setLocked(locked);
            user.setLockTime(null); // an admin lock does not run out, and an open account has no lock time
            user.setFailedLoginAttempts(0);
            user.setFailed2FAAttempts(0);
        });
    }
}
