package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.components.TwoFactorCache;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.utils.TOTPUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Checks a 2FA code and counts the wrong ones. One transaction holds the user's row lock (see
 * {@link AccountLocks#lockRow}) from the lock check to the new count. Parallel codes for one account thus
 * take turns: no more codes are checked than the limit allows, and a code that arrives after the lock is
 * not checked at all. The caller acts on a {@link Outcome#VALID} result only after the method has returned,
 * that is, after the commit.
 */
@Service
public class TwoFactorAttempts {
    private static final Logger logger = LoggerFactory.getLogger(TwoFactorAttempts.class);

    public enum Outcome {
        /** The code is right. The count is cleared, and the change (2FA on or off) is saved. */
        VALID,
        /** The code is wrong. It is counted. */
        INVALID,
        /** The code is wrong, and it was the last try: the account is locked now. */
        NOW_LOCKED,
        /** The account was locked already. No code was checked. */
        LOCKED,
        /** This code was used already. It is not counted. */
        CODE_USED,
        /** The account is closed. No code was checked. */
        CLOSED
    }

    private final AccountLocks accountLocks;
    private final TwoFactorCache twoFactorCache;
    private final TrustedDeviceService trustedDeviceService;

    public TwoFactorAttempts(AccountLocks accountLocks, TwoFactorCache twoFactorCache,
                             TrustedDeviceService trustedDeviceService) {
        this.accountLocks = accountLocks;
        this.twoFactorCache = twoFactorCache;
        this.trustedDeviceService = trustedDeviceService;
    }

    /** The code of the second login step. */
    @Transactional
    public Outcome checkLoginCode(long userId, int code) {
        return check(userId, code, user -> {
        });
    }

    /** The code that turns 2FA on. */
    @Transactional
    public Outcome enable(long userId, int code) {
        return check(userId, code, user -> user.setTwoFactorEnabled(true));
    }

    /** The code that turns 2FA off. It also removes the secret and the trusted devices. */
    @Transactional
    public Outcome disable(long userId, int code) {
        return check(userId, code, user -> {
            user.setTwoFactorEnabled(false);
            user.setSecret(null);
            trustedDeviceService.clearDevicesForUser(user.getId());
        });
    }

    private Outcome check(long userId, int code, Consumer<WebUser> onValid) {
        WebUser user = accountLocks.lockRow(userId).orElseThrow();
        if (user.isClosed()) {
            return Outcome.CLOSED;
        }
        if (accountLocks.isLockedNow(user)) {
            // Locked by wrong codes or passwords: no code is checked, or the lock would not stop guessing
            return Outcome.LOCKED;
        }
        if (twoFactorCache.isCodeUsed(user.getUsername(), code)) {
            return Outcome.CODE_USED;
        }
        if (TOTPUtil.isCodeValid(user.getSecret(), code)) {
            // Under the row lock, so a parallel request with the same code sees it as used
            twoFactorCache.markCodeUsed(user.getUsername(), code);
            user.setFailed2FAAttempts(0);
            onValid.accept(user);
            return Outcome.VALID;
        }
        int fails = user.getFailed2FAAttempts() + 1;
        user.setFailed2FAAttempts(fails);
        if (fails < AccountLocks.MAX_FAILED_TRIES) {
            return Outcome.INVALID;
        }
        user.setLocked(true);
        user.setLockTime(Instant.now());
        logger.warn("Locked {}'s account due to too many wrong 2FA codes!", user.getUsername());
        return Outcome.NOW_LOCKED;
    }
}
