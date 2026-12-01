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

    /** After a login: the wrong passwords before it do not count any more. A locked account keeps its count. */
    @Transactional
    public void clearFailedLogins(long userId) {
        lockRow(userId).filter(user -> !user.isLocked()).ifPresent(user -> user.setFailedLoginAttempts(0));
    }

    /** Counts a wrong password, and locks the account at the limit. */
    @Transactional
    public void countFailedLogin(String username) {
        userRepository.findByUsername(username).flatMap(user -> lockRow(user.getId())).ifPresent(user -> {
            if (isLockedNow(user)) {
                return; // tries on a locked account must not move lockTime forward, or the lock never runs out
            }
            int fails = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(fails);
            if (fails >= MAX_FAILED_TRIES) {
                user.setLocked(true);
                user.setLockTime(Instant.now());
                logger.warn("Locked {}'s account due to too many failed login attempts!", user.getUsername());
            }
        });
    }
}
