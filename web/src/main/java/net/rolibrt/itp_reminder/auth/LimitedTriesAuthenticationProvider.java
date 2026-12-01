package net.rolibrt.itp_reminder.auth;

import net.rolibrt.itp_reminder.services.AccountLocks;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * The password login, with a limit on the passwords that are checked. Before the password check, the login
 * takes a try under the user's row lock ({@link AccountLocks#reserveLoginTry}). A try that is not available
 * (the account is locked now) ends the login as locked, without a password check. Parallel logins thus get
 * no more passwords checked than the limit allows, also when they all read the user before the lock. The
 * right password clears the tries ({@link AccountLocks#loginSucceeded}), unless an admin or wrong 2FA codes
 * locked the account during the password check: then the login ends as locked too.
 */
public class LimitedTriesAuthenticationProvider extends DaoAuthenticationProvider {

    private final AccountLocks accountLocks;

    public LimitedTriesAuthenticationProvider(UserDetailsService userDetailsService, AccountLocks accountLocks) {
        super(userDetailsService);
        this.accountLocks = accountLocks;
    }

    /** Runs after the checks of the account state (locked, closed) on the user as it was read. */
    @Override
    protected void additionalAuthenticationChecks(UserDetails user, UsernamePasswordAuthenticationToken authentication)
            throws AuthenticationException {
        if (!accountLocks.reserveLoginTry(user.getUsername())) {
            throw locked();
        }
        super.additionalAuthenticationChecks(user, authentication); // the password check
        if (!accountLocks.loginSucceeded(user.getUsername())) {
            // An admin or wrong 2FA codes locked the account during the password check
            throw locked();
        }
    }

    /** The same exception as for an account that was locked when it was read, so the same answer. */
    private LockedException locked() {
        return new LockedException(messages.getMessage("AbstractUserDetailsAuthenticationProvider.locked",
                "User account is locked"));
    }
}
